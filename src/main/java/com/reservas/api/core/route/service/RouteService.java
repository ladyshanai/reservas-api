package com.reservas.api.core.route.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.core.route.domain.Route.RouteDetails;
import com.reservas.api.core.route.repository.RouteRepository;
import com.reservas.api.core.slot.repository.SlotRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/** The routes of the company. A route of another one does not exist for it. */
@Service
public class RouteService {

    private static final String NAME_TAKEN = "Ya hay un recorrido con ese nombre.";

    private final RouteRepository routes;
    private final OfferingScheduleRepository schedules;
    private final SlotRepository slots;
    private final EntityManager entityManager;
    private final Clock clock;

    public RouteService(RouteRepository routes, OfferingScheduleRepository schedules, SlotRepository slots,
                        EntityManager entityManager, Clock clock) {
        this.routes = routes;
        this.schedules = schedules;
        this.slots = slots;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Route> list() {
        return routes.findAllByOrderByName();
    }

    @Transactional
    public Route create(RouteDetails details) {
        requireNameFree(details.name(), null);
        return save(new Route(details));
    }

    /** A new name reaches the departures that have not left; the others keep the one their customers saw. */
    @Transactional
    public Route update(Long routeId, RouteDetails details, boolean active) {
        Route route = lock(routeId);
        requireNameFree(details.name(), routeId);
        if (!active && route.isActive()) {
            requireNotScheduled(route);
        }
        boolean renamed = !route.getName().equals(details.name());
        route.change(details);
        if (active) {
            route.activate();
        } else {
            route.deactivate();
        }
        save(route);
        if (renamed) {
            slots.renameRouteFrom(route.getId(), route.getName(), LocalDate.now(clock), LocalTime.now(clock));
        }
        return route;
    }

    /** For something that starts using it: it stays active until the transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public @Nullable Route holdActive(@Nullable Long routeId) {
        if (routeId == null) {
            return null;
        }
        Route route = lock(routeId);
        if (!route.isActive()) {
            throw notFound();
        }
        return route;
    }

    /** With its current state, and nobody else changes it meanwhile: it cannot stop while something starts using it. */
    private Route lock(Long routeId) {
        Route route = routes.findById(routeId).orElseThrow(RouteService::notFound);
        entityManager.refresh(route, LockModeType.PESSIMISTIC_WRITE);
        return route;
    }

    private void requireNameFree(String name, @Nullable Long exceptId) {
        routes.findFirstByNameIgnoreCase(name).filter(other -> !other.getId().equals(exceptId)).ifPresent(other -> {
            throw new ConflictException(NAME_TAKEN);
        });
    }

    private void requireNotScheduled(Route route) {
        schedules.findFirstByRoute_IdAndActiveTrue(route.getId()).ifPresent(schedule -> {
            Offering offering = schedule.getOffering();
            throw new ConflictException("Hay horarios activos de «" + offering.getName()
                    + "» con este recorrido: cambialos o desactivalos primero.");
        });
    }

    private Route save(Route route) {
        try {
            return routes.saveAndFlush(route);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(NAME_TAKEN);
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException("El recorrido no está disponible.");
    }
}
