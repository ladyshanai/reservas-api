package com.reservas.api.core.slot.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.calendar.CalendarDay;
import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.core.slot.repository.SlotRepository;

/** Departures a customer can still use: active and not departed (with free seats, for passengers). */
@Service
public class SlotQueryService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 90;

    private final OfferingRepository offerings;
    private final SlotRepository slots;
    private final Clock clock;

    public SlotQueryService(OfferingRepository offerings, SlotRepository slots, Clock clock) {
        this.offerings = offerings;
        this.slots = slots;
        this.clock = clock;
    }

    /** Departures with free seats. */
    @Transactional(readOnly = true)
    public List<Slot> availableSlots(Long offeringId, LocalDate from, LocalDate to) {
        return upcomingSlots(offeringId, from, to).stream().filter(slot -> slot.freeSeats() > 0).toList();
    }

    /** Days with departures in the range: AVAILABLE if one still has free seats, FULL if all are full. */
    @Transactional(readOnly = true)
    public List<CalendarDay> calendar(Long offeringId, DateRange range) {
        return CalendarDay.summarize(upcomingSlots(offeringId, range.from(), range.to()),
                Slot::getDate, slot -> slot.freeSeats() > 0);
    }

    /** Departures on sale that have not left yet, full or not. */
    @Transactional(readOnly = true)
    public List<Slot> upcomingSlots(Long offeringId, LocalDate from, LocalDate to) {
        offerings.getActiveById(offeringId);
        LocalDate start = from != null ? from : LocalDate.now(clock);
        LocalDate end = to != null ? to : start.plusDays(DEFAULT_DAYS);
        if (end.isBefore(start) || start.plusDays(MAX_DAYS).isBefore(end)) {
            throw new BusinessRuleException("El rango de fechas debe ser válido y de hasta " + MAX_DAYS + " días.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        return slots.findByOfferingIdAndStatusAndDateBetweenOrderByDateAscDepartureTimeAsc(
                        offeringId, SlotStatus.ACTIVE, start, end).stream()
                .filter(slot -> slot.takesNewBookings() && !slot.hasDeparted(now))
                .toList();
    }
}
