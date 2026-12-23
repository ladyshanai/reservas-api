package com.reservas.api.payment;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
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
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** "Registrar cobro" of the panel: the customer paid the company in cash or by transfer. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ManualPaymentTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    ManualPaymentTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Slot slot;
    private AuthenticatedUser admin;
    private PublicClient client;
    private String phone;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 4);
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
    }

    @Test
    void confirmsTheBookingForItsWholePriceAndKeepsWhoRecordedIt() throws Exception {
        ResultActions booked = bookSeats(2);
        String code = codeOf(booked);

        collect(admin, idOf(booked), "CASH")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingCode").value(code))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        client.lookUp(code, phone).andExpect(jsonPath("$.booking.status").value("CONFIRMED"));
        assertThat(paymentsOf(idOf(booked))).singleElement().satisfies(payment -> {
            assertThat(payment).containsEntry("provider", "CASH").containsEntry("status", "APPROVED")
                    .containsEntry("external_id", "user-" + admin.userId());
            assertThat(payment.get("amount")).hasToString("30000.00");
        });
    }

    @Test
    void thePanelShowsHowMuchToCollectAndUntilWhen() throws Exception {
        bookSeats(2);

        mvc.perform(get("/api/v1/admin/door-to-door-bookings").param("date", slot.getDate().toString()).with(as(admin)))
                .andExpect(jsonPath("$[0].appliedPrice").value(30000.00))
                .andExpect(jsonPath("$[0].paymentDueAt").exists());
    }

    @Test
    void replacesAnOnlinePaymentThatWasStartedAndNotPaid() throws Exception {
        ResultActions booked = bookSeats(1);
        client.startCheckout(codeOf(booked), phone).andExpect(status().isCreated());

        collect(admin, idOf(booked), "TRANSFER").andExpect(status().isCreated());

        assertThat(paymentsOf(idOf(booked))).singleElement()
                .satisfies(payment -> assertThat(payment).containsEntry("provider", "TRANSFER"));
        // The customer can no longer pay it online.
        client.startCheckout(codeOf(booked), phone).andExpect(status().isUnprocessableContent());
    }

    @Test
    void anExclusiveTripIsCollectedTheSameWay() throws Exception {
        data.exclusiveOffering(companyId);
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        ResultActions booked = client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","direction":"OUTBOUND","passengers":2,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(tuesday, customer(phone))).andExpect(status().isCreated());

        collect(admin, idOf(booked), "TRANSFER").andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void onlyABookingWaitingForItsPaymentAndInTimeCanBeCollected() throws Exception {
        ResultActions paid = bookSeats(1);
        client.pay(codeOf(paid), phone);
        ResultActions cancelled = bookSeats(1);
        client.changeStatus(codeOf(cancelled), phone, "CANCELLED").andExpect(status().isOk());
        ResultActions overdue = bookSeats(1);
        jdbc.update("UPDATE booking SET payment_due_at = now() - interval '1 minute' WHERE id = ?", idOf(overdue));

        collect(admin, idOf(paid), "CASH").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La reserva no está esperando un pago."));
        collect(admin, idOf(cancelled), "CASH").andExpect(status().isUnprocessableContent());
        collect(admin, idOf(overdue), "CASH").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se venció el tiempo para pagar. Hacé una nueva reserva."));
        assertThat(paymentsOf(idOf(paid))).singleElement()
                .satisfies(payment -> assertThat(payment).containsEntry("provider", "SIMULATED"));
        assertThat(paymentsOf(idOf(cancelled))).isEmpty();
        assertThat(paymentsOf(idOf(overdue))).isEmpty();
    }

    @Test
    void askedTwiceAtOnceItIsRecordedOnce() throws Exception {
        Long bookingId = idOf(bookSeats(1));
        Callable<Integer> collect = () -> collect(admin, bookingId, "CASH").andReturn().getResponse().getStatus();

        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            List<Integer> answers = executor.invokeAll(List.of(collect, collect, collect, collect)).stream()
                    .map(ManualPaymentTest::resultOf).toList();
            assertThat(answers).containsOnlyOnce(201).allMatch(answer -> List.of(201, 409, 422).contains(answer));
        }
        assertThat(paymentsOf(bookingId)).hasSize(1);
    }

    @Test
    void needsAKnownMethodAndTheAdminOfTheCompany() throws Exception {
        Long bookingId = idOf(bookSeats(1));

        collect(admin, bookingId, "CHEQUE").andExpect(status().isBadRequest());
        mvc.perform(post(url(bookingId)).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.method").value("Elegí cómo pagó el cliente"));
        mvc.perform(post(url(bookingId)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"CASH\"}")).andExpect(status().isUnauthorized());
        collect(data.admin(data.newCompany()), bookingId, "CASH").andExpect(status().isNotFound());
        assertThat(paymentsOf(bookingId)).isEmpty();
    }

    private ResultActions bookSeats(int seats) throws Exception {
        return client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), seats, customer(phone))).andExpect(status().isCreated());
    }

    private ResultActions collect(AuthenticatedUser user, Long bookingId, String method) throws Exception {
        return mvc.perform(post(url(bookingId)).with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"%s\"}".formatted(method)));
    }

    private static String url(Long bookingId) {
        return "/api/v1/admin/bookings/" + bookingId + "/payments";
    }

    private static Long idOf(ResultActions booked) throws Exception {
        return longAt(booked, "$.booking.id");
    }

    private List<Map<String, Object>> paymentsOf(Long bookingId) {
        return jdbc.queryForList("SELECT provider, status, amount, external_id FROM payment WHERE booking_id = ?",
                bookingId);
    }

    private static Integer resultOf(Future<Integer> answer) {
        try {
            return answer.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
