package com.reservas.api.transfers.doortodoor;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** "Nueva reserva" of the panel: the rules of the web, with 24 hours to pay. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ManualBookingTest {

    private static final String URL = "/api/v1/admin/door-to-door-bookings";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final TenantContext tenantContext;
    private final PaymentExpiryJob expiryJob;
    private final Clock clock;

    ManualBookingTest(MockMvc mvc, TestData data, JdbcTemplate jdbc, TenantContext tenantContext,
                      PaymentExpiryJob expiryJob, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.tenantContext = tenantContext;
        this.expiryJob = expiryJob;
        this.clock = clock;
    }

    private Long companyId;
    private Offering doorToDoor;
    private AuthenticatedUser admin;
    private PublicClient client;
    private Slot slot;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 4);
    }

    @Test
    void waitsForItsPaymentADayHoldingTheSeats() throws Exception {
        ResultActions booked = book(slot, 3, newPhone())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.booking.seats").value(3))
                .andExpect(jsonPath("$.booking.appliedPrice").value(45000.00))
                .andExpect(jsonPath("$.transfer.originAddress").value("San Martín 123, Rojas"));

        assertThat(dueAt(booked)).isCloseTo(clock.instant().plus(24, ChronoUnit.HOURS),
                within(1, ChronoUnit.MINUTES));
        assertThat(bookedSeats()).isEqualTo(3);
    }

    @Test
    void theCustomerPaysItOnceTheCompanyGivesThemAccess() throws Exception {
        String phone = newPhone();
        String code = codeOf(book(slot, 1, phone));

        client.open(code).andExpect(status().isNotFound());
        client.getAccessFrom(admin, data.bookingId(companyId, code), code);
        client.pay(code);

        client.open(code).andExpect(jsonPath("$.booking.status").value("CONFIRMED"));
    }

    @Test
    void unpaidInTimeItGivesTheSeatsBack() throws Exception {
        String phone = newPhone();
        String code = codeOf(book(slot, 2, phone));
        jdbc.update("UPDATE booking SET payment_due_at = now() - interval '1 minute' WHERE company_id = ? AND code = ?",
                companyId, code);

        tenantContext.runAs(companyId, expiryJob::expireCurrentCompany);

        client.lookUp(code).andExpect(jsonPath("$.status").value("EXPIRED"));
        assertThat(bookedSeats()).isZero();
    }

    @Test
    void theTimeToPayNeverGoesPastTheDeparture() throws Exception {
        LocalDateTime departure = LocalDateTime.now(clock).plusHours(2).truncatedTo(ChronoUnit.MINUTES);
        Slot soon = data.slot(companyId, doorToDoor, departure.toLocalDate(), departure.toLocalTime(), 4);

        assertThat(dueAt(book(soon, 1, newPhone()))).isEqualTo(departure.atZone(clock.getZone()).toInstant());
    }

    @Test
    void followsTheRulesOfTheWeb() throws Exception {
        LocalDateTime past = LocalDateTime.now(clock).minusHours(1);
        Slot departed = data.slot(companyId, doorToDoor, past.toLocalDate(), past.toLocalTime(), 4);
        Slot cancelled = data.slot(companyId, doorToDoor, slot.getDate().plusDays(1), 4);
        jdbc.update("UPDATE slot SET status = 'CANCELLED' WHERE id = ?", cancelled.getId());

        book(slot, 5, newPhone()).andExpect(status().isUnprocessableContent());
        book(departed, 1, newPhone()).andExpect(status().isUnprocessableContent());
        book(cancelled, 1, newPhone()).andExpect(status().isUnprocessableContent());
        book(slot, 11, newPhone()).andExpect(status().isBadRequest());
        book(slot, 1, "15 408616").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['customer.phone']").exists());
        assertThat(bookedSeats()).isZero();
    }

    @Test
    void needsAPriceForTheDay() throws Exception {
        Long otherId = data.newCompany();
        Slot unpriced = data.slot(otherId, data.fixedPriceOffering(otherId), slot.getDate(), 4);

        send(data.admin(otherId), unpriced, 1, newPhone()).andExpect(status().isUnprocessableContent());
    }

    @Test
    void keepsTheDailyLimitPerPhoneButNotTheOnePerConnection() throws Exception {
        String phone = newPhone();
        Slot big = data.slot(companyId, doorToDoor, slot.getDate().plusDays(2), 20);
        for (int i = 0; i < 4; i++) {
            book(big, 1, phone).andExpect(status().isCreated());
        }

        book(big, 1, phone).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Ese teléfono ya llegó al límite de 4 reservas por día."));
        // Every request of this test comes from the same address.
        book(big, 1, newPhone()).andExpect(status().isCreated());
    }

    @Test
    void onlyTheAdminOfTheCompanyCanBook() throws Exception {
        mvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(slot, 1, newPhone())))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(URL).with(as(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(body(slot, 1, newPhone()))).andExpect(status().isForbidden());

        send(data.admin(data.newCompany()), slot, 1, newPhone()).andExpect(status().isNotFound());
        assertThat(bookedSeats()).isZero();
    }

    private ResultActions book(Slot on, int seats, String phone) throws Exception {
        return send(admin, on, seats, phone);
    }

    private ResultActions send(AuthenticatedUser user, Slot on, int seats, String phone) throws Exception {
        return mvc.perform(post(URL).with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body(on, seats, phone)));
    }

    private static String body(Slot on, int seats, String phone) {
        return """
                {"slotId":%d,"seats":%d,"originAddress":"San Martín 123, Rojas","destinationAddress":"Aeroparque",%s}
                """.formatted(on.getId(), seats, customer(phone));
    }

    private int bookedSeats() {
        return jdbc.queryForObject("SELECT booked_seats FROM slot WHERE id = ?", Integer.class, slot.getId());
    }

    private static Instant dueAt(ResultActions booked) throws Exception {
        return Instant.parse(JsonPath.read(booked.andReturn().getResponse().getContentAsString(),
                "$.booking.paymentDueAt"));
    }
}
