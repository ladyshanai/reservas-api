package com.reservas.api.core.offering.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;

/** How the company describes each service on its website. Also a disabled one, to get it ready before enabling it. */
@Service
public class OfferingDescriptionService {

    private static final Logger log = LoggerFactory.getLogger(OfferingDescriptionService.class);

    private final OfferingRepository offerings;
    private final OfferingAccess access;

    public OfferingDescriptionService(OfferingRepository offerings, OfferingAccess access) {
        this.offerings = offerings;
        this.access = access;
    }

    /** @param description blank to go back to the general one */
    @Transactional
    public void change(Long offeringId, @Nullable String description, Long adminId) {
        Offering offering = access.lock(offerings.findById(offeringId)
                .orElseThrow(() -> new NotFoundException("El servicio no existe.")));
        offering.describe(description);
        log.info("Descripción del servicio {} de la empresa {} cambiada por el usuario {}.", offering.getId(),
                offering.getCompanyId(), adminId);
    }
}
