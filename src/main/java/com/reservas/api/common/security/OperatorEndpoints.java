package com.reservas.api.common.security;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import java.util.List;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * All an operator may use of the private API: the daily work. Anything else is for administrators, so a new endpoint
 * starts closed to operators (see EndpointRoleTest).
 */
public final class OperatorEndpoints {

    private static final String ADMIN = "/api/v1/admin";

    static final List<Endpoint> ALL = List.of(
            // Their own account.
            new Endpoint(GET, "/api/v1/users/me"),
            new Endpoint(PUT, "/api/v1/users/me/password"),
            // What the panel shows: the summary, the departures and which services there are.
            new Endpoint(GET, ADMIN + "/dashboard"),
            new Endpoint(GET, ADMIN + "/agenda"),
            new Endpoint(GET, ADMIN + "/offerings"),
            // Bookings.
            new Endpoint(GET, ADMIN + "/door-to-door-bookings"),
            new Endpoint(GET, ADMIN + "/door-to-door-bookings/days"),
            new Endpoint(POST, ADMIN + "/door-to-door-bookings"),
            new Endpoint(PATCH, ADMIN + "/door-to-door-bookings/{bookingId}"),
            new Endpoint(GET, ADMIN + "/exclusive-trips"),
            new Endpoint(GET, ADMIN + "/exclusive-trips/{tripId}"),
            new Endpoint(PATCH, ADMIN + "/exclusive-trips/{tripId}"),
            new Endpoint(POST, ADMIN + "/bookings/{bookingId}/payments"),
            new Endpoint(POST, ADMIN + "/bookings/{bookingId}/access-codes"),
            // Parcels.
            new Endpoint(POST, ADMIN + "/parcel-searches"),
            new Endpoint(GET, ADMIN + "/parcels"),
            new Endpoint(GET, ADMIN + "/parcels/{parcelId}"),
            new Endpoint(GET, ADMIN + "/parcels/{parcelId}/photos/{photoId}"),
            // Only to read them: the base price is the starting point of a quote.
            new Endpoint(GET, ADMIN + "/offerings/{offeringId}/rates"),
            new Endpoint(PUT, ADMIN + "/parcels/{parcelId}/quote"),
            new Endpoint(PATCH, ADMIN + "/parcels/{parcelId}"),
            new Endpoint(PUT, ADMIN + "/slots/{slotId}/parcel-closure"),
            new Endpoint(DELETE, ADMIN + "/slots/{slotId}/parcel-closure"));

    static final RequestMatcher MATCHER = new OrRequestMatcher(ALL.stream().map(Endpoint::matcher).toList());

    private OperatorEndpoints() {
    }

    record Endpoint(HttpMethod method, String path) {

        private RequestMatcher matcher() {
            return PathPatternRequestMatcher.withDefaults().matcher(method, path);
        }
    }
}
