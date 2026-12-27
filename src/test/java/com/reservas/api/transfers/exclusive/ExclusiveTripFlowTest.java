package com.reservas.api.transfers.exclusive;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
        client.pay(trip.code()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        client.open(trip.code())
                .andExpect(jsonPath("$.kind").value("EXCLUSIVE_TRIP"))
                .andExpect(jsonPath("$.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.booking.appliedPrice").value(90000))
                .andExpect(jsonPath("$.exclusiveTrip.requestedTime").value("08:00:00"));

        availableDays(client).andExpect(jsonPath("$[?(@.date == '%s')]".formatted(nextTuesday)).isEmpty());
        send(client, nextTuesday, 1, newPhone())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ese día ya tiene un viaje exclusivo confirmado."));

        adminStatus(trip, "COMPLETED").andExpect(jsonPath("$.trip.status").value("COMPLETED"))
                .andExpect(jsonPath("$.offeringName").value(exclusive.getName()));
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

        client.changeStatus(trip.code(), "CANCELLED")
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"));

        send(client, nextTuesday, 1, newPhone()).andExpect(status().isCreated());
    }

    @Test
    void theCustomerCanOnlyCancelAndTheCompanyCannotQuote() throws Exception {
        Trip trip = book(client, nextTuesday, 1);

        for (String notAllowed : List.of("CONFIRMED", "REJECTED", "COMPLETED")) {
            client.changeStatus(trip.code(), notAllowed)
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

        outsider.open(trip.code()).andExpect(status().isNotFound());
        outsider.changeStatus(trip.code(), "CANCELLED").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/exclusive-trips/{id}", trip.id()).with(as(otherAdmin)))
                .andExpect(status().isNotFound());
        // The day taken in one company is still free in the other one.
        send(outsider, nextTuesday, 1, newPhone()).andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------ helpers

    /** What the customer keeps (the code) and what the admin uses (id). */
    @Test
    void theCustomerChoosesOneOfTheRoutesOnOfferAndPaysItsPrice() throws Exception {
        Long there = data.tripRoute(companyId, "Ida a Rosario");
        Long back = data.tripRoute(companyId, "Vuelta de Rosario");
        Long scheduled = data.route(companyId, "Solo de línea");
        Long foreign = data.tripRoute(data.newCompany(), "Ajeno");
        data.routeRate(companyId, exclusive, back, "STANDARD", "120000.00", LocalDate.now(clock));

        client.read("/exclusive-trips/routes")
                .andExpect(jsonPath("$[*].name", contains("Ida a Rosario", "Vuelta de Rosario")));
        sendWithRoute(null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Elegí el recorrido."));
        for (Long notOffered : List.of(scheduled, foreign, 999_999_999L)) {
            sendWithRoute(notOffered).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("El recorrido no está disponible."));
        }
        sendWithRoute(back).andExpect(status().isCreated())
                .andExpect(jsonPath("$.exclusiveTrip.route").value("Vuelta de Rosario"))
                .andExpect(jsonPath("$.exclusiveTrip.quotedPrice").value(120000.00));
        client.read("").andExpect(jsonPath("$.offerings[0].price.amount").value(90000.00))
                .andExpect(jsonPath("$.offerings[0].priceVaries").value(true));
    }

    private ResultActions sendWithRoute(Long routeId) throws Exception {
        return client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","routeId":%d,"passengers":2,
                 "originAddress":"Av. Siempreviva 742","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(nextTuesday, routeId, customer(newPhone())));
    }

    private record Trip(String code, Long id) {
    }

    private int bookAfter(CountDownLatch start) throws Exception {
        start.await();
        return send(client, nextTuesday, 1, newPhone()).andReturn().getResponse().getStatus();
    }

    private static ResultActions availableDays(PublicClient from) throws Exception {
        return from.read("/exclusive-trips/available-days").andExpect(status().isOk());
    }

    private Trip book(PublicClient from, LocalDate date, int passengers) throws Exception {
        ResultActions created = send(from, date, passengers, newPhone()).andExpect(status().isCreated());
        return new Trip(codeOf(created), data.exclusiveTripId(companyId, codeOf(created)));
    }

    private static ResultActions send(PublicClient from, LocalDate date, int passengers, String phone)
            throws Exception {
        return from.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","passengers":%d,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",
                 "flightCode":"ar1234",%s}
                """.formatted(date, passengers, customer(phone)));
    }

    private ResultActions adminStatus(Trip trip, String status) throws Exception {
        return mvc.perform(patch("/api/v1/admin/exclusive-trips/{id}", trip.id()).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }
}
