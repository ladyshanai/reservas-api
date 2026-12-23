package com.reservas.api.core.rate.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.repository.PricedVariant;
import com.reservas.api.core.rate.repository.RateRepository;

/**
 * Price history of every offering, per variant. Prices are never edited: a new rate starts on a date.
 * Fixed-price offerings charge the rate in force; quoted ones use it as the base price.
 */
@Service
public class RateService {

    private final OfferingRepository offerings;
    private final RateRepository rates;
    private final RateVariants variants;
    private final Clock clock;

    public RateService(OfferingRepository offerings, RateRepository rates, RateVariants variants, Clock clock) {
        this.offerings = offerings;
        this.rates = rates;
        this.variants = variants;
        this.clock = clock;
    }

    /** New price from a date on. Without a variant, the offering's single price (STANDARD). */
    @Transactional
    public Rate create(Long offeringId, String variant, BigDecimal amount, LocalDate validFrom) {
        Offering offering = offerings.getActiveById(offeringId);
        String chosen = variant == null ? Rate.STANDARD : variant;
        if (!variants.of(offering).contains(chosen)) {
            throw new BusinessRuleException("Ese servicio no tiene precio para la opción elegida.");
        }
        if (validFrom.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("La vigencia de un precio no puede empezar en el pasado.");
        }
        if (rates.existsByOfferingIdAndVariantAndValidFrom(offeringId, chosen, validFrom)) {
            throw new ConflictException("Ya hay un precio cargado para esa fecha.");
        }
        return rates.save(new Rate(offering, chosen, amount, validFrom));
    }

    /** Every rate of the offering, newest first. */
    @Transactional(readOnly = true)
    public List<Rate> history(Long offeringId) {
        offerings.getActiveById(offeringId);
        return rates.findByOfferingIdOrderByValidFromDesc(offeringId);
    }

    /**
     * For each variant, the rate in force today plus the ones already scheduled, oldest first: what a
     * customer needs to know the price of any upcoming date. Past rates are not exposed.
     */
    @Transactional(readOnly = true)
    public List<Rate> currentAndUpcoming(Long offeringId) {
        Offering offering = offerings.getActiveById(offeringId);
        LocalDate today = LocalDate.now(clock);
        List<Rate> result = new ArrayList<>();
        for (String variant : variants.of(offering)) {
            rates.findFirstByOfferingIdAndVariantAndValidFromLessThanEqualOrderByValidFromDesc(
                    offeringId, variant, today).ifPresent(result::add);
            result.addAll(rates.findByOfferingIdAndVariantAndValidFromAfterOrderByValidFromAsc(
                    offeringId, variant, today));
        }
        return result;
    }

    /** Active offerings with at least one option (e.g. a parcel size) that has no price today. */
    @Transactional(readOnly = true)
    public List<Offering> offeringsWithoutCurrentRate() {
        Set<PricedVariant> priced = rates.findPricedVariantsOn(LocalDate.now(clock));
        return offerings.findByActiveTrueOrderByName().stream()
                .filter(offering -> variants.of(offering).stream()
                        .anyMatch(variant -> !priced.contains(new PricedVariant(offering.getId(), variant))))
                .toList();
    }

    /** Single price (STANDARD) in force for the offering on the given date. */
    @Transactional(readOnly = true)
    public BigDecimal priceOn(Long offeringId, LocalDate date) {
        return rates.findFirstByOfferingIdAndVariantAndValidFromLessThanEqualOrderByValidFromDesc(
                        offeringId, Rate.STANDARD, date)
                .map(Rate::getAmount)
                .orElseThrow(() -> new BusinessRuleException("El servicio no tiene un precio vigente."));
    }
}
