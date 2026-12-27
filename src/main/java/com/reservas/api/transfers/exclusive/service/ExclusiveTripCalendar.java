package com.reservas.api.transfers.exclusive.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.reservas.api.common.calendar.CalendarDay;
import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.calendar.DayAvailability;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.blockedperiod.service.ClosedDays;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;

/**
 * Which days take an exclusive trip. Everything comes from data:
 * enabled weekdays and passenger limit (offering_schedule), blocked periods and already confirmed trips.
 * Requests are accepted from tomorrow on, with the notice and as far ahead as the company wants.
 */
@Component
public class ExclusiveTripCalendar {

    private final OfferingScheduleRepository schedules;
    private final BlockedPeriodRepository blockedPeriods;
    private final ExclusiveTripRepository trips;
    private final ClosedDays closedDays;
    private final Clock clock;

    public ExclusiveTripCalendar(OfferingScheduleRepository schedules, BlockedPeriodRepository blockedPeriods,
                                 ExclusiveTripRepository trips, ClosedDays closedDays, Clock clock) {
        this.schedules = schedules;
        this.blockedPeriods = blockedPeriods;
        this.trips = trips;
        this.closedDays = closedDays;
        this.clock = clock;
    }

    /** Free days in the range, with the passenger limit of each one. */
    public List<AvailableDay> availableDays(Offering offering, LocalDate from, LocalDate to) {
        LocalDate first = from == null || from.isBefore(firstDay(offering)) ? firstDay(offering) : from;
        LocalDate last = to == null || to.isAfter(lastDay(offering)) ? lastDay(offering) : to;
        if (last.isBefore(first)) {
            return List.of();
        }
        Set<LocalDate> taken = new HashSet<>(trips.findConfirmedDatesBetween(first, last));
        return serviceDays(offering, first, last).entrySet().stream()
                .filter(day -> !taken.contains(day.getKey()))
                .map(day -> new AvailableDay(day.getKey(), day.getValue()))
                .toList();
    }

    /**
     * Days in the range that take exclusive trips: AVAILABLE if still free, FULL if a trip already holds it.
     * Blocked days are CLOSED; days outside the booking window or not enabled are left out.
     */
    public List<CalendarDay> calendar(Offering offering, DateRange range) {
        LocalDate first = range.from().isBefore(firstDay(offering)) ? firstDay(offering) : range.from();
        LocalDate last = range.to().isAfter(lastDay(offering)) ? lastDay(offering) : range.to();
        if (last.isBefore(first)) {
            return List.of();
        }
        Set<LocalDate> taken = new HashSet<>(trips.findConfirmedDatesBetween(first, last));
        List<CalendarDay> withService = serviceDays(offering, first, last).keySet().stream()
                .map(date -> new CalendarDay(date, taken.contains(date) ? DayAvailability.FULL : DayAvailability.AVAILABLE))
                .toList();
        return CalendarDay.withClosed(withService, closedDays.in(new DateRange(first, last), List.of(offering)));
    }

    /** Enabled and not blocked days between first and last, in order, with their passenger limit. */
    private Map<LocalDate, Integer> serviceDays(Offering offering, LocalDate first, LocalDate last) {
        Map<DayOfWeek, Integer> enabled = enabledDays(offering);
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(last, first);
        Map<LocalDate, Integer> days = new LinkedHashMap<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            LocalDate day = date;
            boolean isBlocked = blocked.stream().anyMatch(period -> period.blocks(offering.getId(), day));
            if (enabled.containsKey(day.getDayOfWeek()) && !isBlocked) {
                days.put(day, enabled.get(day.getDayOfWeek()));
            }
        }
        return days;
    }

    /** Fails with the precise reason if the day cannot take this trip. */
    public void requireAvailable(Offering offering, LocalDateTime departure, int passengers) {
        LocalDate date = departure.toLocalDate();
        if (!date.isAfter(LocalDate.now(clock))) {
            throw new BusinessRuleException("El viaje exclusivo se pide desde mañana.");
        }
        offering.requireBookableFor(departure, LocalDateTime.now(clock));
        Integer maxPassengers = enabledDays(offering).get(date.getDayOfWeek());
        if (maxPassengers == null) {
            throw new BusinessRuleException("El viaje exclusivo no está disponible ese día de la semana.");
        }
        if (passengers > maxPassengers) {
            throw new BusinessRuleException("El viaje exclusivo admite hasta " + maxPassengers + " pasajeros.");
        }
        boolean blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(date, date).stream()
                .anyMatch(period -> period.blocks(offering.getId(), date));
        if (blocked) {
            throw new BusinessRuleException("Ese día no está disponible.");
        }
        requireNotTaken(date);
    }

    private void requireNotTaken(LocalDate date) {
        if (trips.existsByConfirmedDate(date)) {
            throw new ConflictException("Ese día ya tiene un viaje exclusivo confirmado.");
        }
    }

    /** Enabled weekdays of the offering with their passenger limit (Integer.MAX_VALUE if none is set). */
    private Map<DayOfWeek, Integer> enabledDays(Offering offering) {
        return schedules.findByOfferingIdAndActiveTrue(offering.getId()).stream()
                .collect(Collectors.toMap(OfferingSchedule::getDayOfWeek,
                        schedule -> schedule.getCapacity() == null ? Integer.MAX_VALUE : schedule.getCapacity(),
                        Math::max));
    }

    /** Never today. A day that starts within the notice still counts: its later hours can be booked. */
    private LocalDate firstDay(Offering offering) {
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        LocalDate afterNotice = offering.firstBookableDeparture(LocalDateTime.now(clock)).toLocalDate();
        return afterNotice.isAfter(tomorrow) ? afterNotice : tomorrow;
    }

    private LocalDate lastDay(Offering offering) {
        return offering.lastBookableDay(LocalDate.now(clock));
    }

    public record AvailableDay(LocalDate date, int maxPassengers) {
    }
}
