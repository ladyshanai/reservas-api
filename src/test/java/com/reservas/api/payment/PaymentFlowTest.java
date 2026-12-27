package com.reservas.api.payment;

import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/**
 * Fixed-price bookings wait for their payment holding their place: confirmed once the (simulated)
 * provider approves it, expired and given back when the time to pay runs out.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class PaymentFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;
    private final TenantContext tenantContext;
    private final PaymentExpiryJob expiryJob;

    PaymentFlowTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc, TenantContext tenantContext,
                    PaymentExpiryJob expiryJob) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
        this.tenantContext = tenantContext;
        this.expiryJob = expiryJob;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Slot slot;
    private PublicClient client;
    private String phone;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 4);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
    }

    @Test
    void aPaidBookingIsConfirmed() throws Exception {
        String code = bookSeats(2);

        client.startCheckout(code)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checkoutUrl").value("/pago/resultado?codigo=" + code));
        client.confirmPayment(code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingCode").value(code))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.customer").doesNotExist());

        client.open(code).andExpect(jsonPath("$.booking.status").value("CONFIRMED"));
        assertThat(paymentStatusOf(code)).isEqualTo("APPROVED");
    }

    @Test
    void theOwnerSeesHowThePaymentStandsApartFromTheBooking() throws Exception {
        String code = bookSeats(1);
        client.open(code)
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paymentStatus").value(nullValue()));

        client.startCheckout(code);
        client.open(code).andExpect(jsonPath("$.paymentStatus").value("PENDING"));
        client.confirmPayment(code);
        client.open(code)
                .andExpect(jsonPath("$.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("APPROVED"));

        client.changeStatus(code, "CANCELLED")
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("APPROVED"));
    }

    @Test
    void aBookingMarkedConfirmedWithoutAPaymentIsNotShownAsPaid() throws Exception {
        String code = bookSeats(1);
        jdbc.update("update booking set status = 'CONFIRMED' where company_id = ? and code = ?", companyId, code);

        client.open(code)
                .andExpect(jsonPath("$.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value(nullValue()));
    }

    @Test
    void theCodeAloneSaysNothingAboutThePayment() throws Exception {
        String code = bookSeats(1);
        client.pay(code);

        client.lookUp(code)
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").doesNotExist());
    }

    @Test
    void confirmingAgainChangesNothingAndAPaidBookingCannotBePaidTwice() throws Exception {
        String code = bookSeats(1);
        client.pay(code);

        client.confirmPayment(code).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        client.startCheckout(code)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La reserva no está esperando un pago."));
    }

    @Test
    void theCheckoutNeedsABrowserThatMayManageTheBooking() throws Exception {
        String code = bookSeats(1);

        PublicClient.of(mvc, data.slugOf(companyId)).startCheckout(code).andExpect(status().isNotFound());
        client.startCheckout("ZZZZZZZZ").andExpect(status().isNotFound());
    }

    @Test
    void checkoutsAtTheSameTimeLeaveOnePayment() throws Exception {
        String code = bookSeats(1);
        Callable<Integer> checkout = () -> client.startCheckout(code).andReturn().getResponse().getStatus();

        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            for (Future<Integer> answer : executor.invokeAll(Collections.nCopies(6, checkout))) {
                assertThat(answer.get()).isIn(201, 409);
            }
        }
        client.confirmPayment(code).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void withoutACheckoutThereIsNothingToConfirm() throws Exception {
        String code = bookSeats(1);

        client.confirmPayment(code).andExpect(status().isUnprocessableContent());
        client.confirmPayment("ZZZZZZZZ")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No encontramos esa reserva en este dispositivo."));
        client.open(code).andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"));
    }

    @Test
    void anUnpaidBookingExpiresAndGivesItsSeatsBack() throws Exception {
        String code = bookSeats(3);
        client.startCheckout(code).andExpect(status().isCreated());
        freeSeats().andExpect(jsonPath("$[0].freeSeats").value(1));

        timeToPayRunsOut(code);
        client.confirmPayment(code)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se venció el tiempo para pagar. Hacé una nueva reserva."));

        assertThat(expireNow()).isEqualTo(1);
        client.open(code).andExpect(jsonPath("$.booking.status").value("EXPIRED"));
        freeSeats().andExpect(jsonPath("$[0].freeSeats").value(4));
        assertThat(paymentStatusOf(code)).isEqualTo("EXPIRED");
        assertThat(expireNow()).isZero();
    }

    @Test
    void aBookingStillInTimeDoesNotExpire() throws Exception {
        String code = bookSeats(1);

        assertThat(expireNow()).isZero();
        client.open(code).andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"));
    }

    @Test
    void anUnpaidBookingCanBeCancelledAndGivesItsSeatsBack() throws Exception {
        String code = bookSeats(2);

        client.changeStatus(code, "CANCELLED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        freeSeats().andExpect(jsonPath("$[0].freeSeats").value(4));
        client.startCheckout(code).andExpect(status().isUnprocessableContent());
    }

    @Test
    void anUnpaidExclusiveTripExpiresAndFreesItsDay() throws Exception {
        data.exclusiveOffering(companyId);
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        String code = codeOf(bookExclusive(tuesday, phone).andExpect(status().isCreated()));
        bookExclusive(tuesday, newPhone()).andExpect(status().isConflict());

        timeToPayRunsOut(code);
        assertThat(expireNow()).isEqualTo(1);

        client.open(code).andExpect(jsonPath("$.booking.status").value("EXPIRED"));
        bookExclusive(tuesday, newPhone()).andExpect(status().isCreated());
    }

    private String bookSeats(int seats) throws Exception {
        return codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Av. Corrientes 1234, CABA",%s}
                """.formatted(slot.getId(), seats, customer(phone))).andExpect(status().isCreated()));
    }

    private ResultActions bookExclusive(LocalDate date, String customerPhone) throws Exception {
        return client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","passengers":2,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(date, customer(customerPhone)));
    }

    private ResultActions freeSeats() throws Exception {
        return client.read("/offerings/{id}/slots", doorToDoor.getId()).andExpect(status().isOk());
    }

    private void timeToPayRunsOut(String code) {
        jdbc.update("UPDATE booking SET payment_due_at = now() - interval '1 minute' WHERE company_id = ? AND code = ?",
                companyId, code);
    }

    private int expireNow() {
        return tenantContext.runAs(companyId, expiryJob::expireCurrentCompany);
    }

    private String paymentStatusOf(String code) {
        return jdbc.queryForObject("""
                SELECT p.status FROM payment p JOIN booking b ON b.id = p.booking_id
                WHERE b.company_id = ? AND b.code = ?""", String.class, companyId, code);
    }
}
