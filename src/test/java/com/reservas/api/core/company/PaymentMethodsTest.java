package com.reservas.api.core.company;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.PaymentDetails;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Each company chooses how its customers can pay, and what happens with a booking paid each way. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class PaymentMethodsTest {

    private static final String METHODS = "/api/v1/admin/company/payment-methods";
    private static final String PASSWORD = "secure-password-1";
    private static final String ACCOUNT = "2850590940090418135201";
    private static final String TRANSFER = """
            {"enabled":true,"holder":"Transportes Prueba","alias":"prueba.viajes","account":"%s",
             "instructions":"Mandanos el comprobante","currentPassword":"%s"}""".formatted(ACCOUNT, PASSWORD);
    private static final String ON = "{\"enabled\":true}";
    private static final String OFF = "{\"enabled\":false}";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TenantContext tenantContext;
    private final PaymentExpiryJob expiryJob;

    PaymentMethodsTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc, PasswordEncoder encoder,
                       TenantContext tenantContext, PaymentExpiryJob expiryJob) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.tenantContext = tenantContext;
        this.expiryJob = expiryJob;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Slot slot;
    private AuthenticatedUser admin;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        admin = adminWithPassword(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    // ------------------------------------------------------------------ what the company offers

    /** Nothing changes for a company that was already collecting online. */
    @Test
    void startsWithOnlyTheOnlinePayment() throws Exception {
        all(admin).andExpect(jsonPath("$[*].method").value(contains("ONLINE", "TRANSFER", "CASH")))
                .andExpect(jsonPath("$[*].enabled").value(contains(true, false, false)))
                .andExpect(jsonPath("$[0].updatedBy").value(nullValue()));
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("ONLINE")));
        assertThat(jdbc.queryForObject("SELECT online_payments_allowed FROM company WHERE slug = 'cs-viajes-y-comisiones'",
                Boolean.class)).isTrue();
    }

    /** Its money would go to the account of another one. */
    @Test
    void aCompanyThatMayNotCollectOnlineStartsWithCashAndCannotTurnItOn() throws Exception {
        data.allowOnlinePayments(companyId, false);

        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("CASH")));
        all(admin).andExpect(jsonPath("$[0].available").value(false));
        save("ONLINE", ON).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("conectá tu cuenta de Mercado Pago")));
        book("ONLINE").andExpect(status().isUnprocessableContent());

        String code = codeOf(book(null).andExpect(status().isCreated()));
        client.startCheckout(code).andExpect(status().isUnprocessableContent());
        // Cash was only there for lack of another one, and it stays.
        save("TRANSFER", TRANSFER).andExpect(status().isOk());
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("TRANSFER", "CASH")));
    }

    @Test
    void keepsWhatIsSavedAndWhoSavedIt() throws Exception {
        save("TRANSFER", TRANSFER).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.alias").value("prueba.viajes"))
                .andExpect(jsonPath("$.updatedBy").value(admin.name()))
                .andExpect(jsonPath("$.updatedAt").exists());

        all(admin).andExpect(jsonPath("$[1].account").value(ACCOUNT))
                .andExpect(jsonPath("$[1].holder").value("Transportes Prueba"));
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("ONLINE", "TRANSFER")))
                .andExpect(content().string(not(containsString(ACCOUNT))))
                .andExpect(content().string(not(containsString("prueba.viajes"))));
    }

    @Test
    void oneMethodAlwaysStaysOn() throws Exception {
        save("ONLINE", OFF).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Tiene que quedar al menos un medio de pago activo."));

        save("CASH", ON).andExpect(status().isOk());
        save("ONLINE", OFF).andExpect(status().isOk());
        save("CASH", OFF).andExpect(status().isUnprocessableContent());
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("CASH")));
    }

    @Test
    void twoChangesAtOnceCannotTurnOffTheLastTwo() throws Exception {
        save("CASH", ON).andExpect(status().isOk());

        Callable<Integer> online = () -> save("ONLINE", OFF).andReturn().getResponse().getStatus();
        Callable<Integer> cash = () -> save("CASH", OFF).andReturn().getResponse().getStatus();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            assertThat(executor.invokeAll(List.of(online, cash)).stream().map(PaymentMethodsTest::resultOf))
                    .containsExactlyInAnyOrder(200, 422);
        }
    }

    // ------------------------------------------------------------------ what customers read

    @Test
    void changingWhereToPayTakesThePassword() throws Exception {
        save("TRANSFER", TRANSFER.replace(PASSWORD, "wrong-password-1")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        save("CASH", "{\"enabled\":true,\"instructions\":\"Transferí a otra.cuenta\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.currentPassword").value("Ingresá tu contraseña actual"));
        all(admin).andExpect(jsonPath("$[1].alias").value(nullValue()));

        save("TRANSFER", TRANSFER).andExpect(status().isOk());
        // Turning it off and on again, with the same details, does not.
        String same = TRANSFER.replace(",\"currentPassword\":\"" + PASSWORD + "\"", "");
        save("TRANSFER", same.replace("true", "false")).andExpect(status().isOk());
        save("TRANSFER", same).andExpect(status().isOk());
        save("TRANSFER", same.replace("prueba.viajes", "otra.cuenta")).andExpect(status().isUnprocessableContent());
    }

    @Test
    void thePasswordCannotBeGuessedHere() throws Exception {
        for (int i = 0; i < 5; i++) {
            save("TRANSFER", TRANSFER.replace(PASSWORD, "wrong-password-" + i))
                    .andExpect(status().isUnprocessableContent());
        }

        save("TRANSFER", TRANSFER).andExpect(status().isTooManyRequests());
    }

    @Test
    void transfersNeedToSayToWhomAndWhere() throws Exception {
        save("TRANSFER", "{\"enabled\":true}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.holder").exists());
        save("TRANSFER", "{\"enabled\":true,\"holder\":\"Ana\",\"currentPassword\":\"%s\"}".formatted(PASSWORD))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors.alias").exists());
        save("TRANSFER", TRANSFER.replace(ACCOUNT, "2850590940090418135202"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors.account").exists());
        save("TRANSFER", TRANSFER.replace("prueba.viajes", "con espacio")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.alias").exists());
        save("CHEQUE", ON).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2850590940090418135201", "0000003100010000000009"})
    void acceptsRealAccountNumbers(String account) {
        assertThat(PaymentDetails.isAccount(account)).isTrue();
        // One digit mistyped, or one missing.
        assertThat(PaymentDetails.isAccount(account.substring(0, 21) + (char) (account.charAt(21) == '9' ? '0'
                : account.charAt(21) + 1))).isFalse();
        assertThat(PaymentDetails.isAccount(account.substring(1))).isFalse();
    }

    @Test
    void isOnlyForTheAdminOfEachCompany() throws Exception {
        save("TRANSFER", TRANSFER).andExpect(status().isOk());
        AuthenticatedUser stranger = data.admin(data.newCompany());

        all(stranger).andExpect(jsonPath("$[1].enabled").value(false)).andExpect(jsonPath("$[1].alias").isEmpty());
        mvc.perform(get(METHODS)).andExpect(status().isUnauthorized());
        mvc.perform(put(METHODS + "/CASH").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(ON))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ bookings

    @Test
    void aBookingToBeTransferredWaitsForHoursAndTellsItsCustomerWhere() throws Exception {
        save("TRANSFER", TRANSFER);

        ResultActions booked = book("TRANSFER").andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paymentOptions.transfer.alias").value("prueba.viajes"))
                .andExpect(jsonPath("$.paymentOptions.transfer.account").value(ACCOUNT))
                .andExpect(jsonPath("$.paymentOptions.cash").isEmpty())
                .andExpect(jsonPath("$.paymentOptions.online").value(true));
        String code = codeOf(booked);

        assertThat(dueAt(code)).isCloseTo(clock.instant().plus(Duration.ofHours(24)), within(1, ChronoUnit.MINUTES));
        // Who only has the code does not see the account.
        PublicClient.of(mvc, data.slugOf(companyId)).lookUp(code).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("prueba.viajes"))));
        PublicClient.of(mvc, data.slugOf(companyId)).open(code).andExpect(status().is4xxClientError())
                .andExpect(content().string(not(containsString("prueba.viajes"))));

        collect(code, "TRANSFER").andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        client.open(code).andExpect(jsonPath("$.paymentOptions").isEmpty());
    }

    @Test
    void theOnlinePaymentKeepsItsMinutesAndNothingElse() throws Exception {
        save("CASH", ON);

        String code = codeOf(book("ONLINE").andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentOptions.online").value(true))
                .andExpect(jsonPath("$.paymentOptions.cash").isEmpty()));

        assertThat(dueAt(code)).isCloseTo(clock.instant().plus(Duration.ofMinutes(30)), within(1, ChronoUnit.MINUTES));
        client.pay(code).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void withSeveralMethodsTheCustomerHasToChooseOneOfThem() throws Exception {
        save("CASH", ON);

        book(null).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors.paymentMethod").exists());
        book("TRANSFER").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.paymentMethod").value(containsString("ya no está disponible")));
        book("CHEQUE").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM booking WHERE company_id = ?", Long.class, companyId))
                .isZero();
    }

    @Test
    void directPaymentNeverWaitsPastTheDeparture() throws Exception {
        save("CASH", ON);
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        slot = data.slot(companyId, doorToDoor, tomorrow, LocalTime.of(0, 1), 4);

        String code = codeOf(book("CASH").andExpect(status().isCreated()));

        assertThat(dueAt(code)).isEqualTo(tomorrow.atTime(0, 1).atZone(clock.getZone()).toInstant());
    }

    @Test
    void theMethodAlreadyChosenStaysWhenTheCompanyTurnsItOff() throws Exception {
        save("TRANSFER", TRANSFER);
        String online = codeOf(book("ONLINE"));
        String transfer = codeOf(book("TRANSFER"));

        save("ONLINE", OFF).andExpect(status().isOk());

        client.startCheckout(transfer).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Esta reserva se paga directamente a la empresa."));
        client.open(transfer).andExpect(jsonPath("$.paymentOptions.online").value(false));
        client.pay(online).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void unpaidInTimeItExpiresAndGivesItsPlaceBack() throws Exception {
        save("CASH", ON);
        String code = codeOf(book("CASH"));
        jdbc.update("UPDATE booking SET payment_due_at = now() - interval '1 minute' WHERE company_id = ? AND code = ?",
                companyId, code);

        assertThat(tenantContext.runAs(companyId, expiryJob::expireCurrentCompany)).isEqualTo(1);

        client.open(code).andExpect(jsonPath("$.booking.status").value("EXPIRED"))
                .andExpect(jsonPath("$.paymentOptions").isEmpty());
        assertThat(jdbc.queryForObject("SELECT booked_seats FROM slot WHERE id = ?", Integer.class, slot.getId()))
                .isZero();
    }

    @Test
    void anExclusiveTripIsPaidTheSameWay() throws Exception {
        save("CASH", ON);
        data.exclusiveOffering(companyId);
        LocalDate tuesday = LocalDate.now(clock).plusDays(2).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

        String code = codeOf(client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","passengers":2,"paymentMethod":"CASH",
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(tuesday, customer(newPhone()))).andExpect(status().isCreated()));

        assertThat(dueAt(code)).isCloseTo(clock.instant().plus(Duration.ofHours(24)), within(1, ChronoUnit.MINUTES));
        mvc.perform(get("/api/v1/admin/agenda").param("date", tuesday.toString()).with(as(admin)))
                .andExpect(jsonPath("$.exclusiveTrips[0].paymentMethod").value("CASH"))
                .andExpect(jsonPath("$.exclusiveTrips[0].paymentDueAt").exists());
    }

    @Test
    void thePanelListsWhatItHasToCollectSoonestFirst() throws Exception {
        save("CASH", ON);
        book("ONLINE");
        String later = codeOf(book("CASH"));
        String sooner = codeOf(book("CASH"));
        jdbc.update("UPDATE booking SET payment_due_at = now() + interval '1 hour' WHERE company_id = ? AND code = ?",
                companyId, sooner);

        mvc.perform(get("/api/v1/admin/dashboard").with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.pending.directPayments[*].bookingId").value(contains(
                        data.bookingId(companyId, sooner).intValue(), data.bookingId(companyId, later).intValue())))
                .andExpect(jsonPath("$.pending.directPayments[0].method").value("CASH"))
                .andExpect(jsonPath("$.pending.directPayments[0].offeringCode").value("DOOR_TO_DOOR"));
        mvc.perform(get("/api/v1/admin/door-to-door-bookings").param("date", slot.getDate().toString()).with(as(admin)))
                .andExpect(jsonPath("$[0].paymentMethod").exists());
    }

    // ------------------------------------------------------------------ helpers

    private AuthenticatedUser adminWithPassword(Long company) {
        AuthenticatedUser created = data.admin(company);
        jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", encoder.encode(PASSWORD), created.userId());
        return created;
    }

    private ResultActions all(AuthenticatedUser user) throws Exception {
        return mvc.perform(get(METHODS).with(as(user))).andExpect(status().isOk());
    }

    private ResultActions save(String method, String json) throws Exception {
        return mvc.perform(put(METHODS + "/" + method).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** @param method null to send none */
    private ResultActions book(String method) throws Exception {
        return client.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA","paymentMethod":%s,%s}
                """.formatted(slot.getId(), method == null ? null : "\"" + method + "\"", customer(newPhone())));
    }

    private ResultActions collect(String code, String method) throws Exception {
        return mvc.perform(post("/api/v1/admin/bookings/{id}/payments", data.bookingId(companyId, code)).with(as(admin))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"%s\"}".formatted(method)));
    }

    private Instant dueAt(String code) {
        return jdbc.queryForObject("SELECT payment_due_at FROM booking WHERE company_id = ? AND code = ?",
                Timestamp.class, companyId, code).toInstant();
    }

    private static Integer resultOf(Future<Integer> answer) {
        try {
            return answer.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
