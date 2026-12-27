package com.reservas.api.core.rate.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.offering.service.SoldRoutes;
import com.reservas.api.core.rate.domain.PriceList;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.repository.RateRepository;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.core.route.service.RouteService;

/**
 * Price history of every offering, per variant. Prices are never edited: a new rate starts on a date.
 * Fixed-price offerings charge the rate in force; quoted ones use it as the base price.
 */
@Service
public class RateService {

    private final OfferingRepository offerings;
    private final OfferingAccess access;
    private final RateRepository rates;
    private final RateVariants variants;
    private final SoldRoutes soldRoutes;
    private final RouteService routes;
    private final Clock clock;

    public RateService(OfferingRepository offerings, OfferingAccess access, RateRepository rates,
                       RateVariants variants, SoldRoutes soldRoutes, RouteService routes, Clock clock) {
        this.offerings = offerings;
        this.access = access;
        this.rates = rates;
        this.variants = variants;
        this.soldRoutes = soldRoutes;
        this.routes = routes;
        this.clock = clock;
    }

    /** New price from a date on. Without a variant, the offering's single price (STANDARD); without a route, for all. */
    @Transactional
    public Rate create(Long offeringId, String variant, @Nullable Long routeId, BigDecimal amount,
                       LocalDate validFrom) {
        Offering offering = access.operational(offeringId);
        String chosen = variant == null ? Rate.STANDARD : variant;
        if (!variants.of(offering).contains(chosen)) {
            throw new BusinessRuleException("Ese servicio no tiene precio para la opción elegida.");
        }
        if (validFrom.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("La vigencia de un precio no puede empezar en el pasado.");
        }
        Route route = routes.holdActive(routeId);
        if (rates.existsStartingOn(offeringId, chosen, routeId, validFrom)) {
            throw new ConflictException("Ya hay un precio cargado para esa fecha.");
        }
        return rates.save(new Rate(offering, chosen, route, amount, validFrom));
    }

    /** Every rate of the offering, newest first. */
    @Transactional(readOnly = true)
    public List<Rate> history(Long offeringId) {
        access.operational(offeringId);
        return rates.findByOfferingIdOrderByValidFromDesc(offeringId);
    }

    /**
     * For each variant, the rate in force today plus the ones already scheduled, oldest first: what a customer needs
     * to know the price of any upcoming date. The general ones and those of the routes they can choose; past rates
     * are not exposed.
     */
    @Transactional(readOnly = true)
    public List<Rate> currentAndUpcoming(Long offeringId) {
        Offering offering = access.enabled(offeringId);
        LocalDate today = LocalDate.now(clock);
        PriceList prices = pricesOf(offeringId);
        Set<@Nullable Long> routeIds = new LinkedHashSet<>();
        routeIds.add(null);
        routeIds.addAll(soldRoutes.idsOf(offering));
        List<Rate> result = new ArrayList<>();
        for (String variant : variants.of(offering)) {
            for (Long routeId : routeIds) {
                result.addAll(prices.currentAndUpcoming(variant, routeId, today));
            }
        }
        return result;
    }

    /** Every price in force today for something the customer can choose, whatever the option and the route. */
    @Transactional(readOnly = true)
    public List<Rate> soldToday(Offering offering) {
        return pricesOf(offering.getId()).inForce(variants.of(offering), soldRoutes.idsOf(offering),
                LocalDate.now(clock));
    }

    /** Enabled offerings with something on sale (e.g. a parcel size, or a route) that has no price today. */
    @Transactional(readOnly = true)
    public List<Offering> offeringsWithoutCurrentRate() {
        LocalDate today = LocalDate.now(clock);
        List<Offering> enabled = offerings.findByStatusOrderByName(OfferingStatus.ENABLED);
        Map<Long, List<Rate>> byOffering = rates.findByOfferingIdIn(enabled.stream().map(Offering::getId).toList())
                .stream().collect(Collectors.groupingBy(rate -> rate.getOffering().getId()));
        return enabled.stream()
                .filter(offering -> !new PriceList(byOffering.getOrDefault(offering.getId(), List.of()))
                        .coversAll(variants.of(offering), soldRoutes.idsOf(offering), today))
                .toList();
    }

    /** Single price (STANDARD) in force for the offering on the given date and route. */
    @Transactional(readOnly = true)
    public BigDecimal priceOn(Long offeringId, @Nullable Long routeId, LocalDate date) {
        return pricesOf(offeringId).inForce(Rate.STANDARD, routeId, date)
                .map(Rate::getAmount)
                .orElseThrow(() -> new BusinessRuleException("El servicio no tiene un precio vigente."));
    }

    private PriceList pricesOf(Long offeringId) {
        return new PriceList(rates.findByOfferingIdOrderByValidFromDesc(offeringId));
    }
}
