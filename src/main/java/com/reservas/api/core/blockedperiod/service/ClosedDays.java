package com.reservas.api.core.blockedperiod.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.offering.domain.Offering;

/** Days the company closed, for the public calendars: only the dates, never the reason. */
@Component
public class ClosedDays {

    private final BlockedPeriodRepository blockedPeriods;
    private final Clock clock;

    public ClosedDays(BlockedPeriodRepository blockedPeriods, Clock clock) {
        this.blockedPeriods = blockedPeriods;
        this.clock = clock;
    }

    /**
     * Days of the range closed for any of the offerings, from today to the last day that can be booked:
     * what the company plans further ahead is not published.
     */
    public List<LocalDate> in(DateRange range, Collection<Offering> offerings) {
        LocalDate today = LocalDate.now(clock);
        LocalDate furthest = offerings.stream().map(offering -> offering.lastBookableDay(today))
                .max(LocalDate::compareTo).orElse(today);
        LocalDate first = range.from().isBefore(today) ? today : range.from();
        LocalDate last = range.to().isAfter(furthest) ? furthest : range.to();
        if (last.isBefore(first)) {
            return List.of();
        }
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(last, first);
        return first.datesUntil(last.plusDays(1))
                .filter(date -> offerings.stream().anyMatch(offering -> isBlocked(blocked, offering, date)))
                .toList();
    }

    private static boolean isBlocked(List<BlockedPeriod> blocked, Offering offering, LocalDate date) {
        return blocked.stream().anyMatch(period -> period.blocks(offering.getId(), date));
    }
}
