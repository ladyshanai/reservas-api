package com.reservas.api.transfers.exclusive.web.dto;

import com.reservas.api.core.route.domain.Route;

public record TripRouteResponse(Long id, String name) {

    public static TripRouteResponse from(Route route) {
        return new TripRouteResponse(route.getId(), route.getName());
    }
}
