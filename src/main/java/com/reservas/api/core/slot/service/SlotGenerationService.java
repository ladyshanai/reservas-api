package com.reservas.api.core.slot.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.offering.service.ScheduleRules;
import com.reservas.api.core.offering.service.ScheduleRules.ScheduleKind;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;

/**
 * Creates concrete slots from the weekly schedules of the current company.
 * Skips blocked periods and never duplicates an existing slot, so it can run any number of times.
 */
@Service
public class SlotGenerationService {

    private final OfferingScheduleRepository schedules;
    private final SlotRepository slots;
    private final BlockedPeriodRepository blockedPeriods;
    private final ScheduleRules scheduleRules;
    private final Clock clock;
    private final int daysAhead;

    public SlotGenerationService(OfferingScheduleRepository schedules, SlotRepository slots,
                                 BlockedPeriodRepository blockedPeriods, ScheduleRules scheduleRules, Clock clock,
                                 @Value("${app.slots.days-ahead}") int daysAhead) {
        this.schedules = schedules;
        this.slots = slots;
        this.blockedPeriods = blockedPeriods;
        this.scheduleRules = scheduleRules;
        this.clock = clock;
        this.daysAhead = daysAhead;
    }

    /** Generates slots for the company in context. Returns how many were created. */
    @Transactional
    public int generateForCurrentCompany() {
        LocalDate from = LocalDate.now(clock);
        LocalDate to = from.plusDays(daysAhead);
        List<OfferingSchedule> rules = schedules.findByActiveTrueAndDepartureTimeNotNullAndCapacityNotNull()
                .stream()
                .filter(rule -> scheduleRules.kindOf(rule.getOffering()) == ScheduleKind.FIXED_DEPARTURE)
                .toList();
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(to, from);
        Set<SlotKey> existing = new HashSet<>();
        slots.findByDateBetween(from, to).forEach(slot -> existing.add(SlotKey.of(slot)));

        int created = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            for (OfferingSchedule rule : rules) {
                if (applies(rule, date, blocked) && existing.add(SlotKey.of(rule, date))) {
                    slots.save(Slot.fromSchedule(rule, date));
                    created++;
                }
            }
        }
        return created;
    }

    private static boolean applies(OfferingSchedule rule, LocalDate date, List<BlockedPeriod> blocked) {
        Long offeringId = rule.getOffering().getId();
        return rule.getDayOfWeek() == date.getDayOfWeek()
                && blocked.stream().noneMatch(period -> period.blocks(offeringId, date));
    }

    private record SlotKey(Long offeringId, LocalDate date, LocalTime time, String route) {
        static SlotKey of(Slot slot) {
            return new SlotKey(slot.getOffering().getId(), slot.getDate(), slot.getDepartureTime(), slot.getRoute());
        }

        static SlotKey of(OfferingSchedule rule, LocalDate date) {
            return new SlotKey(rule.getOffering().getId(), date, rule.getDepartureTime(), rule.getRoute());
        }
    }
}
