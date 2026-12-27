package com.reservas.api.core.route.web.dto;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.route.domain.Route;

/** origin and destination: null in routes from before they had them, until the company completes them. */
public record RouteResponse(Long id, String name, @Nullable String origin, @Nullable String destination,
                            boolean onRequest, boolean active) {

    public static RouteResponse from(Route route) {
        return new RouteResponse(route.getId(), route.getName(), route.getOrigin(), route.getDestination(),
                route.isOnRequest(), route.isActive());
    }
}
