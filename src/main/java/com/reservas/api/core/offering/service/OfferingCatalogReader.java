package com.reservas.api.core.offering.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.repository.RateRepository;

/**
 * What the company offers, as shown to visitors: active offerings with their weekly days and times
 * and the price in force today. Runs for the current company (the caller sets it).
 */
@Component
public class OfferingCatalogReader {

    private final OfferingRepository offerings;
    private final OfferingScheduleRepository schedules;
    private final RateRepository rates;
    private final Clock clock;

    public OfferingCatalogReader(OfferingRepository offerings, OfferingScheduleRepository schedules,
                                 RateRepository rates, Clock clock) {
        this.offerings = offerings;
        this.schedules = schedules;
        this.rates = rates;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CatalogOffering> read() {
        LocalDate today = LocalDate.now(clock);
        return offerings.findByActiveTrueOrderByName().stream().map(offering -> new CatalogOffering(
                offering.getCode(),
                offering.getName(),
                offering.getPricingMode(),
                offering.getBaseOffering() == null ? null : offering.getBaseOffering().getName(),
                offering.getPricingMode() == PricingMode.FIXED ? currentRate(offering, today) : null,
                weeklySchedule(offering)))
                .toList();
    }

    private Rate currentRate(Offering offering, LocalDate today) {
        return rates.findFirstByOfferingIdAndValidFromLessThanEqualOrderByValidFromDesc(offering.getId(), today)
                .orElse(null);
    }

    private List<CatalogSchedule> weeklySchedule(Offering offering) {
        return schedules.findByOfferingIdAndActiveTrue(offering.getId()).stream()
                .map(rule -> new CatalogSchedule(rule.getDayOfWeek(), rule.getDepartureTime(), rule.getRoute()))
                .sorted(Comparator.comparing(CatalogSchedule::dayOfWeek)
                        .thenComparing(CatalogSchedule::departureTime,
                                Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    /** travelsWith: name of the offering whose departures it uses (parcels), or null. rate: null if quoted or unset. */
    public record CatalogOffering(String code, String name, PricingMode pricingMode, String travelsWith, Rate rate,
                                  List<CatalogSchedule> schedules) {
    }

    /** departureTime is null when the time is agreed per trip. */
    public record CatalogSchedule(DayOfWeek dayOfWeek, LocalTime departureTime, String route) {
    }
}
