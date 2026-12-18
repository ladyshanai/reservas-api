package com.reservas.api.transfers.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.transfers.repository.ExclusiveTripRepository;

/**
 * Which days take an exclusive trip. Everything comes from data:
 * enabled weekdays and passenger limit (offering_schedule), blocked periods and already confirmed trips.
 * Requests are accepted from tomorrow on, up to {@link #MAX_DAYS_AHEAD} days.
 */
@Component
public class ExclusiveTripCalendar {

    static final int MAX_DAYS_AHEAD = 90;

    private final OfferingScheduleRepository schedules;
    private final BlockedPeriodRepository blockedPeriods;
    private final ExclusiveTripRepository trips;
    private final Clock clock;

    public ExclusiveTripCalendar(OfferingScheduleRepository schedules, BlockedPeriodRepository blockedPeriods,
                                 ExclusiveTripRepository trips, Clock clock) {
        this.schedules = schedules;
        this.blockedPeriods = blockedPeriods;
        this.trips = trips;
        this.clock = clock;
    }

    /** Free days in the range, with the passenger limit of each one. */
    public List<AvailableDay> availableDays(Offering offering, LocalDate from, LocalDate to) {
        LocalDate first = from == null || from.isBefore(firstDay()) ? firstDay() : from;
        LocalDate last = to == null || to.isAfter(lastDay()) ? lastDay() : to;
        if (last.isBefore(first)) {
            return List.of();
        }
        Map<DayOfWeek, Integer> enabled = enabledDays(offering);
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(last, first);
        Set<LocalDate> taken = new HashSet<>(trips.findConfirmedDatesBetween(first, last));

        List<AvailableDay> days = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
            LocalDate day = date;
            boolean isBlocked = blocked.stream().anyMatch(period -> period.blocks(offering.getId(), day));
            if (enabled.containsKey(day.getDayOfWeek()) && !isBlocked && !taken.contains(day)) {
                days.add(new AvailableDay(day, enabled.get(day.getDayOfWeek())));
            }
        }
        return days;
    }

    /** Fails with the precise reason if the day cannot take this trip. */
    public void requireAvailable(Offering offering, LocalDate date, int passengers) {
        if (date.isBefore(firstDay()) || date.isAfter(lastDay())) {
            throw new BusinessRuleException("El viaje exclusivo se pide desde mañana y hasta "
                    + MAX_DAYS_AHEAD + " días adelante.");
        }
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

    private LocalDate firstDay() {
        return LocalDate.now(clock).plusDays(1);
    }

    private LocalDate lastDay() {
        return LocalDate.now(clock).plusDays(MAX_DAYS_AHEAD);
    }

    public record AvailableDay(LocalDate date, int maxPassengers) {
    }
}
