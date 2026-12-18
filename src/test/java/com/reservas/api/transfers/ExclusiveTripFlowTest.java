package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Exclusive trips without an account: calendar from data, fixed price per trip, one trip per day. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ExclusiveTripFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    ExclusiveTripFlowTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Offering exclusive;
    private PublicClient client;
    private AuthenticatedUser admin;
    private LocalDate nextTuesday;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        exclusive = data.exclusiveOffering(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        admin = data.admin(companyId);
        nextTuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
    }

    @Test
    void bookingIsConfirmedOncePaidAtTheFixedPriceAndTakesTheDay() throws Exception {
        availableDays(client)
                .andExpect(jsonPath("$[?(@.date == '%s')].maxPassengers".formatted(nextTuesday)).value(4))
                .andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextTuesday.plusDays(1))).isEmpty());

        Trip trip = book(client, nextTuesday, 2);
        client.pay(trip.code(), trip.phone()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        client.lookUp(trip.code(), trip.phone())
                .andExpect(jsonPath("$.kind").value("EXCLUSIVE_TRIP"))
                .andExpect(jsonPath("$.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.booking.appliedPrice").value(90000))
                .andExpect(jsonPath("$.exclusiveTrip.requestedTime").value("08:00:00"));

        availableDays(client).andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextTuesday)).isEmpty());
        send(client, nextTuesday, 1, newPhone())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ese día ya tiene un viaje exclusivo confirmado."));

        adminStatus(trip, "COMPLETED").andExpect(jsonPath("$.trip.status").value("COMPLETED"));
    }

    @Test
    void theBookingAnswersWithItsCodeAndDetails() throws Exception {
        send(client, nextTuesday, 2, newPhone())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("EXCLUSIVE_TRIP"))
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.booking.paymentDueAt").isNotEmpty())
                .andExpect(jsonPath("$.booking.appliedPrice").value(90000))
                .andExpect(jsonPath("$.exclusiveTrip.flightCode").value("AR1234"));
    }

    @Test
    void thePriceIsTheRateInForceOnTheTripDateWhateverThePassengers() throws Exception {
        LocalDate weekAfter = nextTuesday.plusWeeks(1);
        data.rate(companyId, exclusive, "120000.00", nextTuesday.plusDays(1));

        send(client, nextTuesday, 4, newPhone()).andExpect(jsonPath("$.booking.appliedPrice").value(90000));
        send(client, weekAfter, 1, newPhone()).andExpect(jsonPath("$.booking.appliedPrice").value(120000));
    }

    @Test
    void withoutAPriceItCannotBeBooked() throws Exception {
        jdbc.update("DELETE FROM rate WHERE offering_id = ?", exclusive.getId());

        send(client, nextTuesday, 1, newPhone())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El servicio no tiene un precio vigente."));
    }

    @Test
    void rulesComeFromTheCalendarData() throws Exception {
        LocalDate nextMonday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate nextThursday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.THURSDAY));
        data.blockDay(companyId, nextThursday);

        send(client, nextMonday, 1, newPhone()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El viaje exclusivo no está disponible ese día de la semana."));
        send(client, nextThursday, 1, newPhone()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Ese día no está disponible."));
        send(client, nextTuesday, 5, newPhone()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El viaje exclusivo admite hasta 4 pasajeros."));
        send(client, LocalDate.now(clock), 1, newPhone()).andExpect(status().isUnprocessableContent());
        availableDays(client).andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextThursday)).isEmpty());
    }

    @Test
    void cancellingFreesTheDay() throws Exception {
        Trip trip = book(client, nextTuesday, 1);

        client.changeStatus(trip.code(), trip.phone(), "CANCELLED")
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"));

        send(client, nextTuesday, 1, newPhone()).andExpect(status().isCreated());
    }

    @Test
    void theCustomerCanOnlyCancelAndTheCompanyCannotQuote() throws Exception {
        Trip trip = book(client, nextTuesday, 1);

        for (String notAllowed : List.of("CONFIRMED", "REJECTED", "COMPLETED")) {
            client.changeStatus(trip.code(), trip.phone(), notAllowed)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Solo se puede cancelar la reserva."));
        }
        adminStatus(trip, "REJECTED").andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/v1/admin/exclusive-trips/{id}/quote", trip.id()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":1000}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void twoCustomersBookingTheSameDayAtOnceOnlyOneWins() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Integer>> results = List.of(
                pool.submit(() -> bookAfter(start)),
                pool.submit(() -> bookAfter(start)));
        start.countDown();
        List<Integer> statuses = List.of(results.get(0).get(), results.get(1).get());
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    void companiesDoNotShareTripsNorCalendars() throws Exception {
        Trip trip = book(client, nextTuesday, 1);
        Long otherCompany = data.newCompany();
        data.exclusiveOffering(otherCompany);
        PublicClient outsider = PublicClient.of(mvc, data.slugOf(otherCompany));
        AuthenticatedUser otherAdmin = data.admin(otherCompany);

        outsider.lookUp(trip.code(), trip.phone()).andExpect(status().isNotFound());
        outsider.changeStatus(trip.code(), trip.phone(), "CANCELLED").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/exclusive-trips/{id}", trip.id()).with(as(otherAdmin)))
                .andExpect(status().isNotFound());
        // The day taken in one company is still free in the other one.
        book(outsider, nextTuesday, 1);
    }

    // ------------------------------------------------------------------ helpers

    /** What the customer keeps (code and phone) and what the admin uses (id). */
    private record Trip(String code, String phone, Long id) {
    }

    private int bookAfter(CountDownLatch start) throws Exception {
        start.await();
        return send(client, nextTuesday, 1, newPhone()).andReturn().getResponse().getStatus();
    }

    private static ResultActions availableDays(PublicClient from) throws Exception {
        return from.read("/exclusive-trips/available-days").andExpect(status().isOk());
    }

    private Trip book(PublicClient from, LocalDate date, int passengers) throws Exception {
        String phone = newPhone();
        ResultActions created = send(from, date, passengers, phone).andExpect(status().isCreated());
        return new Trip(codeOf(created), phone, longAt(created, "$.exclusiveTrip.id"));
    }

    private static ResultActions send(PublicClient from, LocalDate date, int passengers, String phone)
            throws Exception {
        return from.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","direction":"OUTBOUND","passengers":%d,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",
                 "flightCode":"ar1234",%s}
                """.formatted(date, passengers, customer(phone)));
    }

    private ResultActions adminStatus(Trip trip, String status) throws Exception {
        return mvc.perform(patch("/api/v1/admin/exclusive-trips/{id}", trip.id()).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }
}
