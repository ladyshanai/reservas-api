package com.reservas.api.core.offering.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.Offering.OfferingBookingRules;
import com.reservas.api.core.slot.service.SlotGenerationService;

/** How far ahead, with what notice and how many seats at once each service of the company is booked. */
@Service
public class OfferingBookingRulesService {

    private static final Logger log = LoggerFactory.getLogger(OfferingBookingRulesService.class);

    private final OfferingAccess access;
    private final SlotGenerationService generation;

    public OfferingBookingRulesService(OfferingAccess access, SlotGenerationService generation) {
        this.access = access;
        this.generation = generation;
    }

    @Transactional
    public OfferingBookingRules update(Long offeringId, OfferingBookingRules rules, Long adminId) {
        Offering offering = access.operational(offeringId);
        if (offering.getBaseOffering() != null) {
            throw new BusinessRuleException("Este servicio usa las reglas de «"
                    + offering.getBaseOffering().getName() + "», porque viaja en sus salidas.");
        }
        access.lock(offering).changeBookingRules(rules);
        // More days ahead need their departures. With fewer, the ones already there just stop being offered.
        generation.generateForCurrentCompany();
        log.info("Reglas del servicio {} de la empresa {} cambiadas por el usuario {}: {}", offering.getId(),
                offering.getCompanyId(), adminId, rules);
        return offering.bookingRules();
    }
}
