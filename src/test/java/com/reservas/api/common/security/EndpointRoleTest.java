package com.reservas.api.common.security;

import static com.reservas.api.support.AuthHelper.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.support.TestData;

/**
 * What each role may use. A new endpoint of the panel fails here until someone decides who it is for. Until then the
 * API keeps it for administrators.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class EndpointRoleTest {

    private static final String ADMIN = "/api/v1/admin";

    private static final Set<String> ADMIN_ONLY = Set.of(
            // Money that goes back, and changes that reach many bookings at once.
            "POST " + ADMIN + "/bookings/{bookingId}/refunds",
            "PATCH " + ADMIN + "/slots/{slotId}", "POST " + ADMIN + "/slot-generations",
            "GET " + ADMIN + "/blocked-periods", "GET " + ADMIN + "/blocked-periods/affected-bookings",
            "POST " + ADMIN + "/blocked-periods", "DELETE " + ADMIN + "/blocked-periods/{periodId}",
            // Settings.
            "PATCH " + ADMIN + "/offerings/{offeringId}",
            "PUT " + ADMIN + "/offerings/{offeringId}/booking-rules",
            "PUT " + ADMIN + "/offerings/{offeringId}/description",
            "PUT " + ADMIN + "/offerings/{offeringId}/departures",
            "POST " + ADMIN + "/offerings/{offeringId}/rates",
            "GET " + ADMIN + "/offerings/{offeringId}/schedules",
            "POST " + ADMIN + "/offerings/{offeringId}/schedules",
            "PUT " + ADMIN + "/schedules/{scheduleId}", "PATCH " + ADMIN + "/schedules/{scheduleId}",
            "GET " + ADMIN + "/schedules/{scheduleId}/affected-bookings",
            "GET " + ADMIN + "/routes", "POST " + ADMIN + "/routes", "PUT " + ADMIN + "/routes/{routeId}",
            "GET " + ADMIN + "/company/contact", "PUT " + ADMIN + "/company/contact",
            "GET " + ADMIN + "/company/profile", "PUT " + ADMIN + "/company/profile",
            "PUT " + ADMIN + "/company/logo", "DELETE " + ADMIN + "/company/logo",
            "GET " + ADMIN + "/company/home", "PUT " + ADMIN + "/company/home",
            "PUT " + ADMIN + "/company/cover", "DELETE " + ADMIN + "/company/cover",
            "GET " + ADMIN + "/company/booking-rules", "PUT " + ADMIN + "/company/booking-rules",
            "GET " + ADMIN + "/company/payment-methods", "PUT " + ADMIN + "/company/payment-methods/{method}",
            "GET " + ADMIN + "/company/payment-account", "PUT " + ADMIN + "/company/payment-account",
            "POST " + ADMIN + "/company/payment-account/authorizations",
            "POST " + ADMIN + "/company/payment-account/disconnections",
            "GET " + ADMIN + "/company/setup",
            // The team.
            "GET " + ADMIN + "/team", "POST " + ADMIN + "/team", "PATCH " + ADMIN + "/team/{userId}",
            "POST " + ADMIN + "/team/{userId}/links");

    private final RequestMappingHandlerMapping mapping;
    private final MockMvc mvc;
    private final TestData data;

    private AuthenticatedUser operator;
    private AuthenticatedUser admin;

    EndpointRoleTest(@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping, MockMvc mvc,
                     TestData data) {
        this.mapping = mapping;
        this.mvc = mvc;
        this.data = data;
    }

    @BeforeEach
    void company() {
        Long companyId = data.newCompany();
        operator = data.operator(companyId);
        admin = data.admin(companyId);
    }

    @Test
    void everyPrivateEndpointHasItsRole() {
        Set<String> found = new TreeSet<>();
        mapping.getHandlerMethods().forEach((info, method) -> {
            for (RequestMethod verb : info.getMethodsCondition().getMethods()) {
                info.getPatternValues().stream()
                        .filter(path -> path.startsWith(ADMIN) || path.startsWith("/api/v1/users"))
                        .forEach(path -> found.add(verb + " " + path));
            }
        });

        Set<String> listed = new TreeSet<>(ADMIN_ONLY);
        listed.addAll(forOperators());
        assertThat(found).isEqualTo(listed);
        assertThat(ADMIN_ONLY).doesNotContainAnyElementsOf(forOperators());
    }

    @Test
    void anOperatorIsRejectedInAllTheRest() throws Exception {
        for (String endpoint : ADMIN_ONLY) {
            assertThat(statusOf(endpoint, operator)).as(endpoint).isEqualTo(403);
            assertThat(statusOf(endpoint, admin)).as(endpoint).isNotIn(401, 403);
        }
    }

    @Test
    void bothRolesReachTheDailyWork() throws Exception {
        for (String endpoint : forOperators()) {
            assertThat(statusOf(endpoint, operator)).as(endpoint).isNotIn(401, 403);
            assertThat(statusOf(endpoint, admin)).as(endpoint).isNotIn(401, 403);
        }
    }

    /** With ids of nothing: only whether the request got through the door matters. */
    private int statusOf(String endpoint, AuthenticatedUser user) throws Exception {
        String[] parts = endpoint.split(" ");
        String path = parts[1].replace("{method}", "CASH").replaceAll("\\{\\w+}", "0");
        return mvc.perform(request(HttpMethod.valueOf(parts[0]), path).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getStatus();
    }

    private static Set<String> forOperators() {
        return OperatorEndpoints.ALL.stream().map(endpoint -> endpoint.method() + " " + endpoint.path())
                .collect(Collectors.toSet());
    }
}
