package com.reservas.api.core.rate.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.repository.RateRepository;

/** Price history of an offering. Prices are never edited: a new rate starts on a date. */
@Service
public class RateService {

    private final OfferingRepository offerings;
    private final RateRepository rates;
    private final Clock clock;

    public RateService(OfferingRepository offerings, RateRepository rates, Clock clock) {
        this.offerings = offerings;
        this.rates = rates;
        this.clock = clock;
    }

    @Transactional
    public Rate create(Long offeringId, BigDecimal amount, LocalDate validFrom) {
        Offering offering = offerings.getActiveById(offeringId);
        if (validFrom.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("La vigencia de un precio no puede empezar en el pasado.");
        }
        if (rates.existsByOfferingIdAndValidFrom(offeringId, validFrom)) {
            throw new ConflictException("Ya hay un precio cargado para esa fecha.");
        }
        return rates.save(new Rate(offering, amount, validFrom));
    }

    @Transactional(readOnly = true)
    public List<Rate> history(Long offeringId) {
        offerings.getActiveById(offeringId);
        return rates.findByOfferingIdOrderByValidFromDesc(offeringId);
    }

    /**
     * Rate in force today plus the ones already scheduled, oldest first: what a customer needs
     * to know the price of any upcoming departure. Past rates are not exposed.
     * Quoted offerings have no rates, so the list is empty.
     */
    @Transactional(readOnly = true)
    public List<Rate> currentAndUpcoming(Long offeringId) {
        offerings.getActiveById(offeringId);
        LocalDate today = LocalDate.now(clock);
        List<Rate> result = new ArrayList<>();
        rates.findFirstByOfferingIdAndValidFromLessThanEqualOrderByValidFromDesc(offeringId, today)
                .ifPresent(result::add);
        result.addAll(rates.findByOfferingIdAndValidFromAfterOrderByValidFromAsc(offeringId, today));
        return result;
    }

    /** Price in force for the offering on the given date. */
    @Transactional(readOnly = true)
    public BigDecimal priceOn(Long offeringId, LocalDate date) {
        return rates.findFirstByOfferingIdAndValidFromLessThanEqualOrderByValidFromDesc(offeringId, date)
                .map(Rate::getAmount)
                .orElseThrow(() -> new BusinessRuleException("El servicio no tiene un precio vigente."));
    }
}
