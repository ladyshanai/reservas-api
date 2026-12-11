package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.support.TestData;
import com.reservas.api.transfers.service.ExclusiveTripService;

/** Exclusive trips: calendar from data, quote with agreed time, one confirmed trip per day. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ExclusiveTripFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final TenantContext tenantContext;
    private final ExclusiveTripService tripService;

    ExclusiveTripFlowTest(MockMvc mvc,
                          TestData data,
                          Clock clock,
                          TenantContext tenantContext,
                          ExclusiveTripService tripService) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.tenantContext = tenantContext;
        this.tripService = tripService;
    }

    private Long companyId;
    private AuthenticatedUser customer;
    private AuthenticatedUser admin;
    private LocalDate nextTuesday;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        data.exclusiveOffering(companyId);
        customer = data.customer(companyId);
        admin = data.admin(companyId);
        nextTuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
    }

    @Test
    void fullFlowAndTheDayBecomesTaken() throws Exception {
        availableDays(customer)
                .andExpect(jsonPath("$[?(@.date == '%s')].maxPassengers".formatted(nextTuesday)).value(4))
                .andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextTuesday.plusDays(1))).isEmpty());

        Long tripId = idOf(request(customer, nextTuesday, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.flightCode").value("AR1234")));
        quote(admin, tripId, "{\"price\":95000,\"agreedTime\":\"10:30\"}")
                .andExpect(jsonPath("$.trip.status").value("QUOTED"))
                .andExpect(jsonPath("$.trip.agreedTime").value("10:30:00"))
                .andExpect(jsonPath("$.customer.name").exists());
        customerStatus(customer, tripId, "CONFIRMED").andExpect(jsonPath("$.status").value("CONFIRMED"));

        availableDays(customer).andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextTuesday)).isEmpty());
        request(data.customer(companyId), nextTuesday, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ese día ya tiene un viaje exclusivo confirmado."));

        adminStatus(tripId, "COMPLETED").andExpect(jsonPath("$.trip.status").value("COMPLETED"));
    }

    @Test
    void withoutATimeTheQuoteConfirmsTheRequestedOne() throws Exception {
        Long tripId = idOf(request(customer, nextTuesday, 1));

        quote(admin, tripId, "{\"price\":80000}").andExpect(jsonPath("$.trip.agreedTime").value("08:00:00"));
    }

    @Test
    void rulesComeFromTheCalendarData() throws Exception {
        LocalDate nextMonday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate nextThursday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.THURSDAY));
        data.blockDay(companyId, nextThursday);

        request(customer, nextMonday, 1).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El viaje exclusivo no está disponible ese día de la semana."));
        request(customer, nextThursday, 1).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Ese día no está disponible."));
        request(customer, nextTuesday, 5).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El viaje exclusivo admite hasta 4 pasajeros."));
        request(customer, LocalDate.now(clock), 1).andExpect(status().isUnprocessableContent());
        availableDays(customer).andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextThursday)).isEmpty());
    }

    @Test
    void cancellingFreesTheDay() throws Exception {
        Long tripId = confirmedTrip(customer, nextTuesday);

        customerStatus(customer, tripId, "CANCELLED").andExpect(jsonPath("$.status").value("CANCELLED"));

        request(data.customer(companyId), nextTuesday, 1).andExpect(status().isCreated());
    }

    @Test
    void invalidStepsAreRejected() throws Exception {
        Long tripId = idOf(request(customer, nextTuesday, 1));

        customerStatus(customer, tripId, "CONFIRMED").andExpect(status().isUnprocessableContent());
        adminStatus(tripId, "COMPLETED").andExpect(status().isUnprocessableContent());
        customerStatus(customer, tripId, "COMPLETED").andExpect(status().isUnprocessableContent());
        quote(customer, tripId, "{\"price\":1000}").andExpect(status().isForbidden());
    }

    @Test
    void twoCustomersAcceptingTheSameDayAtOnceOnlyOneWins() throws Exception {
        AuthenticatedUser other = data.customer(companyId);
        Long first = quotedTrip(customer, nextTuesday);
        Long second = quotedTrip(other, nextTuesday);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Boolean>> results = List.of(
                pool.submit(() -> accept(start, first, customer)),
                pool.submit(() -> accept(start, second, other)));
        start.countDown();
        int confirmed = 0;
        for (Future<Boolean> result : results) {
            confirmed += result.get() ? 1 : 0;
        }
        pool.shutdown();

        assertThat(confirmed).isEqualTo(1);
    }

    @Test
    void companiesDoNotShareTripsNorCalendars() throws Exception {
        Long tripId = confirmedTrip(customer, nextTuesday);
        Long otherCompany = data.newCompany();
        data.exclusiveOffering(otherCompany);
        AuthenticatedUser outsider = data.customer(otherCompany);
        AuthenticatedUser otherAdmin = data.admin(otherCompany);

        mvc.perform(get("/api/v1/exclusive-trips/{id}", tripId).with(as(outsider))).andExpect(status().isNotFound());
        customerStatus(outsider, tripId, "CANCELLED").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/exclusive-trips/{id}", tripId).with(as(otherAdmin)))
                .andExpect(status().isNotFound());
        // The day taken in one company is still free in the other one.
        confirmedTrip(outsider, nextTuesday);
    }

    // ------------------------------------------------------------------ helpers

    private boolean accept(CountDownLatch start, Long tripId, AuthenticatedUser user) throws InterruptedException {
        start.await();
        try {
            tenantContext.runAs(companyId, () -> tripService.changeStatus(tripId, user.userId(),
                    BookingStatus.CONFIRMED));
            return true;
        } catch (ConflictException e) {
            return false;
        }
    }

    private Long quotedTrip(AuthenticatedUser user, LocalDate date) throws Exception {
        Long tripId = idOf(request(user, date, 1).andExpect(status().isCreated()));
        AuthenticatedUser companyAdmin = user.companyId().equals(companyId) ? admin : data.admin(user.companyId());
        quote(companyAdmin, tripId, "{\"price\":90000}").andExpect(status().isOk());
        return tripId;
    }

    private Long confirmedTrip(AuthenticatedUser user, LocalDate date) throws Exception {
        Long tripId = quotedTrip(user, date);
        customerStatus(user, tripId, "CONFIRMED").andExpect(status().isOk());
        return tripId;
    }

    private ResultActions availableDays(AuthenticatedUser user) throws Exception {
        return mvc.perform(get("/api/v1/exclusive-trips/available-days").with(as(user))).andExpect(status().isOk());
    }

    private ResultActions request(AuthenticatedUser user, LocalDate date, int passengers) throws Exception {
        String body = """
                {"date":"%s","requestedTime":"08:00","direction":"OUTBOUND","passengers":%d,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",
                 "flightCode":"ar1234"}
                """.formatted(date, passengers);
        return mvc.perform(post("/api/v1/exclusive-trips").with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions quote(AuthenticatedUser user, Long tripId, String body) throws Exception {
        return mvc.perform(put("/api/v1/admin/exclusive-trips/{id}/quote", tripId).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions customerStatus(AuthenticatedUser user, Long tripId, String status) throws Exception {
        return mvc.perform(patch("/api/v1/exclusive-trips/{id}", tripId).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private ResultActions adminStatus(Long tripId, String status) throws Exception {
        return mvc.perform(patch("/api/v1/admin/exclusive-trips/{id}", tripId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
