package com.reservas.api.core.offering;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.web.RequiresOffering;

/**
 * Every endpoint says which service it belongs to, or is listed here as common to all of them. A new one that does
 * neither fails, so it cannot be left answering for a service that the company has disabled.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EndpointOfferingTest {

    private static final String PUBLIC = "/api/v1/public/companies/{slug}";
    private static final String ADMIN = "/api/v1/admin";

    /** They work with whatever services the company has. */
    private static final Set<String> COMMON = Set.of(
            "GET /api/v1/csrf-token",
            "POST /api/v1/sessions", "GET /api/v1/users/me", "PUT /api/v1/users/me/password",
            "GET " + PUBLIC, "GET " + PUBLIC + "/offerings", "GET " + PUBLIC + "/logo",
            "GET " + PUBLIC + "/cover",
            // "Mis reservas": customers always reach the bookings they already made.
            "POST " + PUBLIC + "/booking-lookups",
            "GET " + PUBLIC + "/bookings",
            "GET " + PUBLIC + "/bookings/{code}", "PATCH " + PUBLIC + "/bookings/{code}",
            "POST " + PUBLIC + "/bookings/{code}/access-codes", "POST " + PUBLIC + "/bookings/{code}/accesses",
            "DELETE " + PUBLIC + "/bookings/{code}/accesses/current",
            "POST " + PUBLIC + "/bookings/{code}/checkouts",
            "POST " + PUBLIC + "/bookings/{code}/payment-confirmations",
            "POST /api/v1/public/payment-notifications", "GET /api/v1/public/payment-account-callback",
            "GET " + ADMIN + "/company/payment-account", "PUT " + ADMIN + "/company/payment-account",
            "POST " + ADMIN + "/company/payment-account/authorizations",
            "POST " + ADMIN + "/company/payment-account/disconnections",
            // The staff of the company.
            "POST " + PUBLIC + "/account-links/lookups", "PUT " + PUBLIC + "/account-links/password",
            "GET " + ADMIN + "/team", "POST " + ADMIN + "/team", "PATCH " + ADMIN + "/team/{userId}",
            "POST " + ADMIN + "/team/{userId}/links", "GET " + ADMIN + "/company/setup",
            // The panel, for any booking of the company.
            "POST " + ADMIN + "/bookings/{bookingId}/payments", "POST " + ADMIN + "/bookings/{bookingId}/refunds",
            "POST " + ADMIN + "/bookings/{bookingId}/access-codes",
            "GET " + ADMIN + "/offerings", "PATCH " + ADMIN + "/offerings/{offeringId}",
            "GET " + ADMIN + "/company/contact", "PUT " + ADMIN + "/company/contact",
            "GET " + ADMIN + "/company/profile", "PUT " + ADMIN + "/company/profile",
            "PUT " + ADMIN + "/company/logo", "DELETE " + ADMIN + "/company/logo",
            "GET " + ADMIN + "/company/home", "PUT " + ADMIN + "/company/home",
            "PUT " + ADMIN + "/company/cover", "DELETE " + ADMIN + "/company/cover",
            "GET " + ADMIN + "/company/booking-rules", "PUT " + ADMIN + "/company/booking-rules",
            "GET " + ADMIN + "/company/payment-methods", "PUT " + ADMIN + "/company/payment-methods/{method}",
            "GET " + ADMIN + "/routes", "POST " + ADMIN + "/routes", "PUT " + ADMIN + "/routes/{routeId}",
            // They leave the disabled services out by themselves.
            "GET " + ADMIN + "/agenda", "GET " + ADMIN + "/dashboard", "POST " + ADMIN + "/slot-generations",
            "GET " + ADMIN + "/blocked-periods", "GET " + ADMIN + "/blocked-periods/affected-bookings",
            "POST " + ADMIN + "/blocked-periods", "DELETE " + ADMIN + "/blocked-periods/{periodId}");

    /** The request itself brings the service: its own service class asks OfferingAccess (see OfferingStatusTest). */
    private static final Set<String> CHECKED_BY_ID = Set.of(
            "GET " + PUBLIC + "/offerings/{offeringId}/slots", "GET " + PUBLIC + "/offerings/{offeringId}/calendar",
            "GET " + PUBLIC + "/offerings/{offeringId}/rates",
            "PUT " + ADMIN + "/offerings/{offeringId}/booking-rules",
            "PUT " + ADMIN + "/offerings/{offeringId}/description",
            "PUT " + ADMIN + "/offerings/{offeringId}/departures",
            "GET " + ADMIN + "/offerings/{offeringId}/rates", "POST " + ADMIN + "/offerings/{offeringId}/rates",
            "GET " + ADMIN + "/offerings/{offeringId}/schedules",
            "POST " + ADMIN + "/offerings/{offeringId}/schedules",
            "PUT " + ADMIN + "/schedules/{scheduleId}", "PATCH " + ADMIN + "/schedules/{scheduleId}",
            "GET " + ADMIN + "/schedules/{scheduleId}/affected-bookings", "PATCH " + ADMIN + "/slots/{slotId}");

    private final RequestMappingHandlerMapping mapping;

    EndpointOfferingTest(@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping) {
        this.mapping = mapping;
    }

    @Test
    void everyEndpointBelongsToAServiceOrIsCommon() {
        Set<String> undeclared = new TreeSet<>();
        mapping.getHandlerMethods().forEach((info, method) -> {
            if (method.getBeanType().getPackageName().startsWith("com.reservas.api") && !requiresOffering(method)) {
                for (RequestMethod verb : info.getMethodsCondition().getMethods()) {
                    info.getPatternValues().forEach(path -> undeclared.add(verb + " " + path));
                }
            }
        });

        Set<String> listed = new TreeSet<>(COMMON);
        listed.addAll(CHECKED_BY_ID);
        assertThat(undeclared).isSubsetOf(listed);
    }

    private static boolean requiresOffering(HandlerMethod method) {
        return method.hasMethodAnnotation(RequiresOffering.class)
                || AnnotatedElementUtils.hasAnnotation(method.getBeanType(), RequiresOffering.class);
    }
}
