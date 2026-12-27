package com.reservas.api.core.offering.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.Offering.OfferingBookingRules;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.service.RateService;

/**
 * What the company offers, as shown to visitors: enabled offerings with their weekly days and times
 * and the lowest price in force today (the price, or the "from" price of offerings with options or
 * quoted ones). Runs for the current company (the caller sets it).
 */
@Component
public class OfferingCatalogReader {

    private final OfferingRepository offerings;
    private final OfferingScheduleRepository schedules;
    private final RateService rates;

    public OfferingCatalogReader(OfferingRepository offerings, OfferingScheduleRepository schedules,
                                 RateService rates) {
        this.offerings = offerings;
        this.schedules = schedules;
        this.rates = rates;
    }

    @Transactional(readOnly = true)
    public List<CatalogOffering> read() {
        return offerings.findByStatusOrderByName(OfferingStatus.ENABLED).stream().map(this::toCatalog).toList();
    }

    private CatalogOffering toCatalog(Offering offering) {
        List<Rate> prices = rates.soldToday(offering);
        return new CatalogOffering(
                offering.getCode(),
                offering.getName(),
                offering.getDescription(),
                offering.getPricingMode(),
                offering.getBaseOffering() == null ? null : offering.getBaseOffering().getName(),
                rulesOf(offering),
                lowestOf(prices),
                vary(prices),
                weeklySchedule(offering));
    }

    /** Parcels on the departures of a base service are booked as far ahead as it is. */
    private static OfferingBookingRules rulesOf(Offering offering) {
        Offering base = offering.getBaseOffering();
        return base == null ? offering.bookingRules() : base.bookingRules();
    }

    private static Rate lowestOf(List<Rate> prices) {
        return prices.stream().min(Comparator.comparing(Rate::getAmount)).orElse(null);
    }

    private static boolean vary(List<Rate> prices) {
        return prices.stream().map(Rate::getAmount).map(BigDecimal::stripTrailingZeros).distinct().count() > 1;
    }

    private List<CatalogSchedule> weeklySchedule(Offering offering) {
        return schedules.findByOfferingIdAndActiveTrue(offering.getId()).stream()
                .map(rule -> new CatalogSchedule(rule.getDayOfWeek(), rule.getDepartureTime(),
                        rule.getRoute() == null ? null : rule.getRoute().getName()))
                .sorted(Comparator.comparing(CatalogSchedule::dayOfWeek)
                        .thenComparing(CatalogSchedule::departureTime,
                                Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    /**
     * travelsWith: name of the offering whose departures it uses (parcels), or null. rate: the lowest price, null if
     * unset. description: null while the company did not write one.
     */
    public record CatalogOffering(String code, String name, String description, PricingMode pricingMode,
                                  String travelsWith, OfferingBookingRules rules, Rate rate, boolean priceVaries,
                                  List<CatalogSchedule> schedules) {
    }

    /** departureTime is null when the time is agreed per trip. */
    public record CatalogSchedule(DayOfWeek dayOfWeek, LocalTime departureTime, String route) {
    }
}
