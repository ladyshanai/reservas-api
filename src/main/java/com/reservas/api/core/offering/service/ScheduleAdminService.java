package com.reservas.api.core.offering.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.core.route.service.RouteService;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.slot.service.SlotGenerationService;
import com.reservas.api.core.slot.web.dto.AdminSlotResponse;

/**
 * Weekly rules (days, times, routes, capacity) edited by the company.
 * Changes reach the future slots of the rule; past slots are never touched.
 */
@Service
public class ScheduleAdminService {

    private final OfferingScheduleRepository schedules;
    private final OfferingAccess offerings;
    private final SlotRepository slots;
    private final BookingRepository bookings;
    private final SlotGenerationService generation;
    private final ScheduleRules scheduleRules;
    private final RouteService routes;
    private final Clock clock;

    public ScheduleAdminService(OfferingScheduleRepository schedules, OfferingAccess offerings,
                                SlotRepository slots, BookingRepository bookings,
                                SlotGenerationService generation, ScheduleRules scheduleRules,
                                RouteService routes, Clock clock) {
        this.schedules = schedules;
        this.offerings = offerings;
        this.slots = slots;
        this.bookings = bookings;
        this.generation = generation;
        this.scheduleRules = scheduleRules;
        this.routes = routes;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<OfferingSchedule> list(Long offeringId) {
        offerings.operational(offeringId);
        return schedules.findByOfferingIdOrderByDayOfWeekAscDepartureTimeAsc(offeringId);
    }

    /**
     * Active bookings on the future slots of a rule, by date: the customers that moving or deactivating it would
     * touch, to see them before doing it. Changes nothing.
     */
    @Transactional(readOnly = true)
    public List<Booking> affectedBookings(Long scheduleId) {
        OfferingSchedule rule = find(scheduleId);
        return activeBookings(notDeparted(
                slots.findByScheduleIdAndDateGreaterThanEqual(rule.getId(), LocalDate.now(clock))));
    }

    /** New rule, of the kind its offering uses. Its slots are created right away. */
    @Transactional
    public OfferingSchedule create(Long offeringId, DayOfWeek day, LocalTime time, @Nullable Long routeId,
                                   Integer capacity) {
        Offering offering = offerings.operational(offeringId);
        requireFits(offering, time, routeId, capacity);
        OfferingSchedule rule = new OfferingSchedule(offering, day, time, routes.holdActive(routeId), capacity);
        try {
            schedules.saveAndFlush(rule);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Ese horario ya existe para el servicio.");
        }
        generation.generateForCurrentCompany();
        return rule;
    }

    /**
     * Changes time, route and capacity of a rule and of its future slots.
     * A lower capacity is rejected if any slot already sold more seats.
     * If the time or route changes, the customers already booked are returned so Carlos can tell them.
     */
    @Transactional
    public ScheduleChange update(Long scheduleId, LocalTime time, @Nullable Long routeId, Integer capacity) {
        OfferingSchedule rule = find(scheduleId);
        requireFits(rule.getOffering(), time, routeId, capacity);
        Route route = Objects.equals(routeId, rule.getRouteId()) ? rule.getRoute() : routes.holdActive(routeId);
        List<Slot> future = futureSlots(rule);
        List<Slot> oversold = future.stream()
                .filter(slot -> slot.getStatus() == SlotStatus.ACTIVE && capacity != null
                        && slot.getBookedSeats() > capacity)
                .toList();
        if (!oversold.isEmpty()) {
            throw new ConflictException("Hay salidas con más lugares vendidos que el cupo nuevo.",
                    Map.of("slots", oversold.stream().map(AdminSlotResponse::from).toList()));
        }
        LocalTime oldTime = rule.getDepartureTime();
        Long oldRoute = rule.getRouteId();
        rule.update(time, route, capacity);
        boolean moved = !Objects.equals(oldTime, rule.getDepartureTime()) || !Objects.equals(oldRoute, rule.getRouteId());
        for (Slot slot : future) {
            slot.changeCapacity(rule.getCapacity());
            if (moved) {
                slot.reschedule(rule.getDepartureTime(), route);
            }
        }
        try {
            schedules.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Ya existe ese horario o una salida en ese horario.");
        }
        List<Booking> affected = moved ? activeBookings(future) : List.of();
        return new ScheduleChange(rule, affected);
    }

    /**
     * Deactivating deletes the future slots that never had a booking. The others stay for the customers they
     * already have, whose bookings are returned, but take no new ones. Activating puts all of them back on sale.
     */
    @Transactional
    public ScheduleChange setActive(Long scheduleId, boolean active) {
        OfferingSchedule rule = find(scheduleId);
        if (active) {
            requireFits(rule.getOffering(), rule.getDepartureTime(), rule.getRouteId(), rule.getCapacity());
            routes.holdActive(rule.getRouteId());
            rule.activate();
            schedules.flush();
            generation.generateForCurrentCompany();
            return new ScheduleChange(rule, List.of());
        }
        return deactivate(rule);
    }

    /** Every rule of a service that starts travelling on the departures of another. */
    void deactivateAll(Offering offering) {
        schedules.findByOfferingIdAndActiveTrue(offering.getId()).forEach(this::deactivate);
    }

    private ScheduleChange deactivate(OfferingSchedule rule) {
        rule.deactivate();
        List<Slot> kept = new ArrayList<>();
        for (Slot slot : futureSlots(rule)) {
            if (!bookings.existsBySlotId(slot.getId())) {
                slots.delete(slot);
            } else {
                kept.add(slot);
            }
        }
        return new ScheduleChange(rule, activeBookings(kept));
    }

    private void requireFits(Offering offering, LocalTime time, @Nullable Long routeId, Integer capacity) {
        switch (scheduleRules.kindOf(offering)) {
            case FIXED_DEPARTURE -> {
                requireTime(time);
                if (capacity == null) {
                    throw new BusinessRuleException("Un horario con hora fija necesita un cupo.");
                }
            }
            case CARGO_DEPARTURE -> {
                requireTime(time);
                if (capacity != null) {
                    throw new BusinessRuleException("Las salidas de este servicio no llevan pasajeros: no tienen cupo.");
                }
            }
            case AGREED_TIME -> {
                if (time != null) {
                    throw new BusinessRuleException("La hora se acuerda en cada viaje: este servicio no lleva hora de salida.");
                }
                if (routeId != null) {
                    throw new BusinessRuleException("El recorrido se elige en cada viaje: este horario no lleva uno.");
                }
            }
            case SHARED -> throw new BusinessRuleException(
                    "Este servicio viaja en las salidas de otro: no lleva horarios propios.");
        }
    }

    private static void requireTime(LocalTime time) {
        if (time == null) {
            throw new BusinessRuleException("Indicá la hora de salida.");
        }
    }

    private OfferingSchedule find(Long scheduleId) {
        OfferingSchedule rule = schedules.findById(scheduleId)
                .orElseThrow(() -> new NotFoundException("El horario no existe."));
        offerings.operational(rule.getOffering().getId());
        return rule;
    }

    /** Slots of the rule that have not left yet, locked against concurrent bookings. */
    private List<Slot> futureSlots(OfferingSchedule rule) {
        return notDeparted(slots.findByScheduleFromForUpdate(rule.getId(), LocalDate.now(clock)));
    }

    private List<Slot> notDeparted(List<Slot> slotList) {
        LocalDateTime now = LocalDateTime.now(clock);
        return slotList.stream().filter(slot -> !slot.hasDeparted(now)).toList();
    }

    private List<Booking> activeBookings(List<Slot> slotList) {
        if (slotList.isEmpty()) {
            return List.of();
        }
        return bookings.findBySlotIdInAndStatusInOrderById(slotList.stream().map(Slot::getId).toList(),
                        BookingStatus.active()).stream()
                .sorted(Comparator.comparing(Booking::getDate))
                .toList();
    }

    /** Result of a change: the rule as it is now and the bookings whose customers should be told. */
    public record ScheduleChange(OfferingSchedule schedule, List<Booking> affectedBookings) {
    }
}
