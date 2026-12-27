package com.reservas.api.core.slot.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.offering.service.ScheduleRules;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;

/**
 * Creates concrete slots from the weekly schedules of the current company.
 * Skips offerings that take no bookings and blocked periods, and never duplicates an existing slot, so it can run any number of times.
 */
@Service
public class SlotGenerationService {

    private final OfferingScheduleRepository schedules;
    private final SlotRepository slots;
    private final BlockedPeriodRepository blockedPeriods;
    private final ScheduleRules scheduleRules;
    private final Clock clock;

    public SlotGenerationService(OfferingScheduleRepository schedules, SlotRepository slots,
                                 BlockedPeriodRepository blockedPeriods, ScheduleRules scheduleRules, Clock clock) {
        this.schedules = schedules;
        this.slots = slots;
        this.blockedPeriods = blockedPeriods;
        this.scheduleRules = scheduleRules;
        this.clock = clock;
    }

    /** Generates slots for the company in context. Returns how many were created. */
    @Transactional
    public int generateForCurrentCompany() {
        LocalDate from = LocalDate.now(clock);
        List<OfferingSchedule> rules = schedules.findByActiveTrueAndDepartureTimeNotNull()
                .stream()
                .filter(rule -> rule.getOffering().isEnabled())
                .filter(rule -> scheduleRules.kindOf(rule.getOffering()).hasDepartures())
                .toList();
        // Each service is booked as far ahead as its company wants.
        LocalDate to = rules.stream().map(rule -> rule.getOffering().lastBookableDay(from))
                .max(Comparator.naturalOrder()).orElse(from);
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(to, from);
        Set<SlotKey> existing = new HashSet<>();
        slots.findByDateBetween(from, to).forEach(slot -> existing.add(SlotKey.of(slot)));

        int created = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            for (OfferingSchedule rule : rules) {
                if (!date.isAfter(rule.getOffering().lastBookableDay(from)) && applies(rule, date, blocked)
                        && existing.add(SlotKey.of(rule, date))) {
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

    private record SlotKey(Long offeringId, LocalDate date, LocalTime time, @Nullable Long routeId) {
        static SlotKey of(Slot slot) {
            return new SlotKey(slot.getOffering().getId(), slot.getDate(), slot.getDepartureTime(), slot.getRouteId());
        }

        static SlotKey of(OfferingSchedule rule, LocalDate date) {
            return new SlotKey(rule.getOffering().getId(), date, rule.getDepartureTime(), rule.getRouteId());
        }
    }
}
