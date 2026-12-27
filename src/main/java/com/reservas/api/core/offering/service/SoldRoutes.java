package com.reservas.api.core.offering.service;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.offering.service.ScheduleRules.ScheduleKind;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.core.route.repository.RouteRepository;

/** Which routes a customer can choose in each service, whatever the way it uses its weekly rules. */
@Component
public class SoldRoutes {

    private final RouteRepository routes;
    private final OfferingScheduleRepository schedules;
    private final ScheduleRules scheduleRules;

    public SoldRoutes(RouteRepository routes, OfferingScheduleRepository schedules, ScheduleRules scheduleRules) {
        this.routes = routes;
        this.schedules = schedules;
        this.scheduleRules = scheduleRules;
    }

    /** Offered in the trips with an agreed time. */
    public List<Route> onRequest() {
        return routes.findByOnRequestTrueAndActiveTrueOrderByName();
    }

    /** Their ids, with a null for what is sold without a route. Never empty. */
    public Set<@Nullable Long> idsOf(Offering offering) {
        Offering departures = offering.getBaseOffering() == null ? offering : offering.getBaseOffering();
        Set<@Nullable Long> ids = new HashSet<>();
        if (scheduleRules.kindOf(departures) == ScheduleKind.AGREED_TIME) {
            onRequest().forEach(route -> ids.add(route.getId()));
        } else {
            schedules.findByOfferingIdAndActiveTrue(departures.getId()).stream()
                    .map(OfferingSchedule::getRouteId).forEach(ids::add);
        }
        return ids.isEmpty() ? Collections.singleton(null) : ids;
    }
}
