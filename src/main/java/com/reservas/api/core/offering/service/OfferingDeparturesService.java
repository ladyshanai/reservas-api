package com.reservas.api.core.offering.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;

/**
 * Whether a service travels on the departures of another or has its own. Only while it is disabled: then nobody is
 * waiting for anything (see OfferingStatusService), so no booking changes its departure.
 */
@Service
public class OfferingDeparturesService {

    private static final Logger log = LoggerFactory.getLogger(OfferingDeparturesService.class);

    private final OfferingRepository offerings;
    private final OfferingAccess access;
    private final ScheduleRules scheduleRules;
    private final ScheduleAdminService schedules;

    public OfferingDeparturesService(OfferingRepository offerings, OfferingAccess access, ScheduleRules scheduleRules,
                                     ScheduleAdminService schedules) {
        this.offerings = offerings;
        this.access = access;
        this.scheduleRules = scheduleRules;
        this.schedules = schedules;
    }

    /** Asking for what it already does changes nothing. */
    @Transactional
    public void change(Long offeringId, boolean shared, Long adminId) {
        Offering offering = access.lock(offerings.findById(offeringId)
                .orElseThrow(() -> new NotFoundException("El servicio no existe.")));
        Offering base = scheduleRules.baseCodeOf(offering).flatMap(offerings::findByCode)
                .orElseThrow(() -> new BusinessRuleException("Este servicio no puede usar las salidas de otro."));
        if (shared == (offering.getBaseOffering() != null)) {
            return;
        }
        if (offering.isOperational()) {
            throw new ConflictException("Para cambiar en qué salidas viaja, el servicio tiene que estar deshabilitado.");
        }
        if (shared) {
            // Its own departures stop: nobody could book them, and the panel would still show them.
            schedules.deactivateAll(offering);
            offering.shareDeparturesOf(base);
        } else {
            offering.useOwnDepartures();
        }
        log.info("Servicio {} de la empresa {}: {} por el usuario {}.", offering.getId(), offering.getCompanyId(),
                shared ? "pasó a usar las salidas de " + base.getCode() : "pasó a tener salidas propias", adminId);
    }
}
