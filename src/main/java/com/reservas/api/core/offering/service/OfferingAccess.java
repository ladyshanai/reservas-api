package com.reservas.api.core.offering.service;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * The only door to the services of the current company. One that is off answers 404, the same as one that the company
 * never had: new bookings need it enabled; the panel, that it is not disabled.
 */
@Component
public class OfferingAccess {

    private static final String NOT_FOUND = "El servicio no está disponible.";

    private final OfferingRepository offerings;
    private final EntityManager entityManager;

    public OfferingAccess(OfferingRepository offerings, EntityManager entityManager) {
        this.offerings = offerings;
        this.entityManager = entityManager;
    }

    /** For customers: a service they can book. */
    public Offering enabled(String code) {
        return enabled(offerings.findByCode(code));
    }

    public Offering enabled(Long id) {
        return enabled(offerings.findById(id));
    }

    /** For the panel: a service that takes bookings or still has some to finish. */
    public Offering operational(String code) {
        return operational(offerings.findByCode(code));
    }

    public Offering operational(Long id) {
        return operational(offerings.findById(id));
    }

    /**
     * For a new booking: keeps the service enabled until the transaction ends. Whoever wants to close it waits, and
     * then finds this booking; if it was closed first, this fails. Bookings do not wait for each other.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Offering holdEnabled(Offering offering) {
        entityManager.refresh(offering, LockModeType.PESSIMISTIC_READ);
        return enabled(Optional.of(offering));
    }

    /** To change its status, or something its status depends on: one at a time, and with its current status. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Offering lock(Offering offering) {
        entityManager.refresh(offering, LockModeType.PESSIMISTIC_WRITE);
        return offering;
    }

    private static Offering enabled(Optional<Offering> found) {
        return found.filter(Offering::isEnabled).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private static Offering operational(Optional<Offering> found) {
        return found.filter(Offering::isOperational).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }
}
