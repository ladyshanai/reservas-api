package com.reservas.api.payment;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Collections;
import java.util.HexFormat;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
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

/** Paying with Mercado Pago, against a stub that answers over HTTP like its Orders API. */
@SpringBootTest(properties = {"app.payments.provider=mercadopago", "app.payments.mercadopago.webhook-secret=secreto"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class, ConnectedAccounts.class})
class MercadoPagoFlowTest {

    private static final MercadoPagoStub MERCADO_PAGO = new MercadoPagoStub();
    private static final String REFUNDS = "/api/v1/admin/bookings/{id}/refunds";
    private static final String NOTICES = "/api/v1/public/payment-notifications";
    private static final String EMAIL = "ana@example.com";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;
    private final TenantContext tenantContext;
    private final PaymentExpiryJob expiryJob;
    private final ConnectedAccounts accounts;

    MercadoPagoFlowTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc, TenantContext tenantContext,
                        PaymentExpiryJob expiryJob, ConnectedAccounts accounts) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
        this.tenantContext = tenantContext;
        this.expiryJob = expiryJob;
        this.accounts = accounts;
    }

    @DynamicPropertySource
    static void mercadoPago(DynamicPropertyRegistry registry) {
        ConnectedAccounts.configure(registry, MERCADO_PAGO);
    }

    private Long companyId;
    private Offering doorToDoor;
    private Slot slot;
    private AuthenticatedUser admin;
    private String account;
    private PublicClient client;
    private String phone;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 4);
        admin = data.admin(companyId);
        account = accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
    }

    @AfterEach
    void mercadoPagoIsBack() {
        MERCADO_PAGO.setDown(false);
        MERCADO_PAGO.setWithoutBalance(false);
        MERCADO_PAGO.setSlowRefunds(false);
    }

    @Test
    void theOrderChargesTheWholePriceOfTheBookingAndExpiresWithIt() throws Exception {
        String code = bookSeats(2);

        checkout(code).andExpect(status().isCreated()).andExpect(jsonPath("$.checkoutUrl")
                .value("https://www.mercadopago.com.ar/checkout/v1/redirect?order_id=" + MERCADO_PAGO.orderOf(code)));

        String order = MERCADO_PAGO.requestOf(code);
        assertThat((String) JsonPath.read(order, "$.total_amount")).isEqualTo("30000.00");
        assertThat((String) JsonPath.read(order, "$.items[0].unit_price")).isEqualTo("30000.00");
        assertThat((String) JsonPath.read(order, "$.payer.email")).isEqualTo(EMAIL);
        assertThat((String) JsonPath.read(order, "$.expiration_time")).isIn("PT29M", "PT30M");
        assertThat((String) JsonPath.read(order, "$.config.online.success_url"))
                .endsWith("/pago/resultado?codigo=" + code);
        assertThat((String) JsonPath.read(order, "$.config.payment_method.not_allowed_types[0]")).isEqualTo("ticket");
        assertThat(order).doesNotContain(phone).doesNotContain(PublicClient.NAME);
    }

    @Test
    void fromLocalhostItDoesNotAskToBringTheCustomerBackOnItsOwn() throws Exception {
        String code = started();
        assertThat(MERCADO_PAGO.requestOf(code)).doesNotContain("auto_return");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void aFailureLeavesItsCodeInTheLogButNoCustomerData(CapturedOutput log) throws Exception {
        String code = started();
        MERCADO_PAGO.setDown(true);

        client.confirmPayment(code).andExpect(status().isServiceUnavailable());

        assertThat(log.getOut()).contains("500 [internal_error]").doesNotContain(EMAIL);
    }

    @Test
    void withoutAnEmailItAsksForOne() throws Exception {
        String code = bookSeats(1);

        client.startCheckout(code).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.email").exists());
        assertThat(MERCADO_PAGO.ordersOf(code)).isEmpty();
    }

    @Test
    void comingBackFromAnApprovedPaymentConfirmsTheBooking() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");

        client.confirmPayment(code).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertThat(paymentOf(code)).isEqualTo("APPROVED");
    }

    @Test
    void whoOnlyHasTheCodeNeverMakesUsAskMercadoPago() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");
        // Any question to Mercado Pago would now fail with a 503.
        MERCADO_PAGO.setDown(true);
        PublicClient stranger = PublicClient.of(mvc, data.slugOf(companyId));

        stranger.lookUp(code).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
        stranger.confirmPayment(code).andExpect(status().isNotFound());
    }

    @Test
    void comingBackWithoutPayingConfirmsNothing() throws Exception {
        String code = started();

        client.confirmPayment(code).andExpect(status().isUnprocessableContent());
        MERCADO_PAGO.customer(code, "failed");
        client.confirmPayment(code).andExpect(status().isUnprocessableContent());

        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void aPaymentUnderReviewKeepsTheBookingWaiting() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processing");

        client.confirmPayment(code).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
    }

    @Test
    void payingAgainUsesTheSameOrderWhileItIsOpenAndAnotherOnceItFailed() throws Exception {
        String code = started();
        checkout(code).andExpect(status().isCreated());
        assertThat(MERCADO_PAGO.ordersOf(code)).hasSize(1);

        MERCADO_PAGO.customer(code, "failed");
        checkout(code).andExpect(status().isCreated());
        assertThat(MERCADO_PAGO.ordersOf(code)).hasSize(2);
    }

    @Test
    void payingAgainWhatIsAlreadyPaidGoesToTheResult() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");

        checkout(code).andExpect(jsonPath("$.checkoutUrl").value("/pago/resultado?codigo=" + code));

        assertThat(bookingOf(code)).isEqualTo("CONFIRMED");
        assertThat(MERCADO_PAGO.ordersOf(code)).hasSize(1);
    }

    @Test
    void onlyOneOfTheCheckoutsAskedAtOnceReachesTheCustomer() throws Exception {
        String code = bookSeats(1);
        Callable<ResultActions> checkout = () -> checkout(code);

        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            for (Future<ResultActions> answer : executor.invokeAll(Collections.nCopies(6, checkout))) {
                var response = answer.get().andReturn().getResponse();
                assertThat(response.getStatus()).isIn(201, 409);
                if (response.getStatus() == 201) {
                    assertThat(response.getContentAsString()).contains(externalIdOf(code));
                }
            }
        }
    }

    @Test
    void aSignedNoticeConfirmsTheBookingAndRepeatingItChangesNothing() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");

        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());
        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());

        assertThat(bookingOf(code)).isEqualTo("CONFIRMED");
        assertThat(paymentOf(code)).isEqualTo("APPROVED");
    }

    @Test
    void aNoticeProvesNothingByItself() throws Exception {
        String code = started();

        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());

        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ts=1,v1=00", "v1=abc", "ts=1", "basura"})
    void aNoticeWithoutAValidSignatureIsRejected(String signature) throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");

        mvc.perform(post(NOTICES).param("data.id", MERCADO_PAGO.orderOf(code))
                .param("type", "order").header("x-request-id", "r1").header("x-signature", signature))
                .andExpect(status().isUnauthorized());

        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void aSignatureOnlyWorksForItsOrder() throws Exception {
        String paid = started();
        String other = started();
        MERCADO_PAGO.customer(other, "processed");

        mvc.perform(post(NOTICES).param("data.id", MERCADO_PAGO.orderOf(other))
                .param("type", "order").header("x-request-id", "r1")
                .header("x-signature", signature(MERCADO_PAGO.orderOf(paid), "r1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aNoticeOfAnUnknownOrderIsIgnored() throws Exception {
        notice("ORDDESCONOCIDA").andExpect(status().isOk());
    }

    @Test
    void theCustomersOfASuspendedCompanyWhoJustPaidStillCount() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");
        jdbc.update("UPDATE company SET active = FALSE WHERE id = ?", companyId);

        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());

        assertThat(bookingOf(code)).isEqualTo("CONFIRMED");
    }

    @Test
    void eachCompanyCollectsInItsOwnAccount() throws Exception {
        String mine = paid();
        String myAccount = account;
        Long myCompany = companyId;
        setUp();
        String theirs = paid();

        assertThat(MERCADO_PAGO.accountOf(MERCADO_PAGO.orderOf(mine))).isEqualTo(myAccount);
        assertThat(MERCADO_PAGO.accountOf(MERCADO_PAGO.orderOf(theirs))).isEqualTo(account).isNotEqualTo(myAccount);
        assertThat(paymentColumn(theirs, "account_id")).isEqualTo(account);

        // One notice only reaches the booking of its order.
        MERCADO_PAGO.customer(mine, "refunded");
        notice(MERCADO_PAGO.orderOf(mine)).andExpect(status().isOk());
        assertThat(paymentOf(theirs)).isEqualTo("APPROVED");
        companyId = myCompany;
        assertThat(paymentOf(mine)).isEqualTo("REFUNDED");
    }

    @Test
    void theCustomerComesBackToTheWebsiteOfTheCompany() throws Exception {
        String slug = data.slugOf(companyId);
        String code = bookSeats(1);

        client.at(slug + ".localhost").send("/bookings/" + code + "/checkouts", """
                {"email":"%s"}""".formatted(EMAIL)).andExpect(status().isCreated());

        assertThat((String) JsonPath.read(MERCADO_PAGO.requestOf(code), "$.config.online.success_url"))
                .isEqualTo("http://" + slug + ".localhost:5173/pago/resultado?codigo=" + code);
    }

    @Test
    void anOrderForAnotherAmountNeverConfirms() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");
        MERCADO_PAGO.amount(code, "1.00");

        client.confirmPayment(code).andExpect(status().isServiceUnavailable());
        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isServiceUnavailable());

        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void whenMercadoPagoIsDownNothingIsConfirmedNorExpired() throws Exception {
        String code = started();
        MERCADO_PAGO.setDown(true);

        client.confirmPayment(code).andExpect(status().isServiceUnavailable());
        timeToPayRanOut(code, 1);
        assertThat(expireNow()).isZero();
        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");

        MERCADO_PAGO.setDown(false);
        assertThat(expireNow()).isEqualTo(1);
    }

    @Test
    void expiringClosesTheOrderSoItCannotBePaidLater() throws Exception {
        String code = started();
        timeToPayRanOut(code, 1);

        assertThat(expireNow()).isEqualTo(1);

        assertThat(bookingOf(code)).isEqualTo("EXPIRED");
        assertThat(MERCADO_PAGO.statusOf(MERCADO_PAGO.orderOf(code))).isEqualTo("canceled");
        freeSeats(4);
    }

    @Test
    void aBookingPaidJustInTimeIsConfirmedInsteadOfExpired() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");
        timeToPayRanOut(code, 1);

        assertThat(expireNow()).isZero();

        assertThat(bookingOf(code)).isEqualTo("CONFIRMED");
        freeSeats(3);
    }

    @Test
    void aPaymentUnderReviewHoldsThePlaceHalfAnHourMore() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processing");
        timeToPayRanOut(code, 29);
        assertThat(expireNow()).isZero();
        freeSeats(3);

        timeToPayRanOut(code, 31);
        assertThat(expireNow()).isEqualTo(1);
        freeSeats(4);

        // Approved after all: the seats may be someone else's by now, so the booking stays expired.
        MERCADO_PAGO.customer(code, "processed");
        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());
        assertThat(bookingOf(code)).isEqualTo("EXPIRED");
        assertThat(paymentOf(code)).isEqualTo("TO_REFUND");
        freeSeats(4);
        client.confirmPayment(code).andExpect(status().isUnprocessableContent());
    }

    @Test
    void cancellingClosesTheOrder() throws Exception {
        String code = started();

        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());

        await().untilAsserted(() ->
                assertThat(MERCADO_PAGO.statusOf(MERCADO_PAGO.orderOf(code))).isEqualTo("canceled"));
        assertThat(paymentOf(code)).isEqualTo("PENDING");
    }

    @Test
    void cancellingTheDepartureClosesTheOrdersOfItsBookings() throws Exception {
        String code = started();

        mvc.perform(patch("/api/v1/admin/slots/{id}", slot.getId()).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());

        assertThat(bookingOf(code)).isEqualTo("CANCELLED");
        await().untilAsserted(() ->
                assertThat(MERCADO_PAGO.statusOf(MERCADO_PAGO.orderOf(code))).isEqualTo("canceled"));
    }

    @Test
    void cancellingWhatWasJustPaidLeavesTheMoneyToRefund() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");

        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());

        await().untilAsserted(() -> assertThat(paymentOf(code)).isEqualTo("TO_REFUND"));
        assertThat(bookingOf(code)).isEqualTo("CANCELLED");
    }

    @Test
    void collectingInCashClosesTheOrderFirst() throws Exception {
        String code = started();

        collect(code).andExpect(status().isCreated());

        assertThat(MERCADO_PAGO.statusOf(MERCADO_PAGO.orderOf(code))).isEqualTo("canceled");
        assertThat(bookingOf(code)).isEqualTo("CONFIRMED");
    }

    @Test
    void whatWasPaidOnlineIsNotCollectedAgain() throws Exception {
        String paid = started();
        MERCADO_PAGO.customer(paid, "processed");
        collect(paid).andExpect(status().isConflict());
        assertThat(bookingOf(paid)).isEqualTo("CONFIRMED");
        assertThat(externalIdOf(paid)).isEqualTo(MERCADO_PAGO.orderOf(paid));

        String underReview = started();
        MERCADO_PAGO.customer(underReview, "processing");
        collect(underReview).andExpect(status().isConflict());
        assertThat(bookingOf(underReview)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void aRefundOrADisputeMadeAtMercadoPagoIsWrittenDown() throws Exception {
        String refunded = paid();
        MERCADO_PAGO.customer(refunded, "refunded");
        notice(MERCADO_PAGO.orderOf(refunded)).andExpect(status().isOk());
        notice(MERCADO_PAGO.orderOf(refunded)).andExpect(status().isOk());
        assertThat(paymentOf(refunded)).isEqualTo("REFUNDED");

        String disputed = paid();
        MERCADO_PAGO.customer(disputed, "charged_back");
        notice(MERCADO_PAGO.orderOf(disputed)).andExpect(status().isOk());
        assertThat(paymentOf(disputed)).isEqualTo("DISPUTED");
    }

    @Test
    void theCompanyRefundsACancelledBookingOnceAndItIsWrittenDown() throws Exception {
        String code = cancelledAfterPaying();
        int before = MERCADO_PAGO.refunds();
        dayBookings().andExpect(jsonPath("$[0].payment.status").value("APPROVED"))
                .andExpect(jsonPath("$[0].payment.online").value(true))
                .andExpect(jsonPath("$[0].payment.refundable").value(true));

        refund(code).andExpect(status().isCreated()).andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        assertThat(MERCADO_PAGO.statusOf(externalIdOf(code))).isEqualTo("refunded");
        assertThat(paymentColumn(code, "refunded_by")).isEqualTo(admin.userId().toString());
        assertThat(paymentColumn(code, "refunded_at")).isNotNull();
        dayBookings().andExpect(jsonPath("$[0].payment.status").value("REFUNDED"))
                .andExpect(jsonPath("$[0].payment.refundable").value(false));
        refund(code).andExpect(status().isUnprocessableContent());
        assertThat(MERCADO_PAGO.refunds()).isEqualTo(before + 1);
    }

    @Test
    void aPaymentThatCameTooLateIsPendingInTheHomePageUntilItIsRefunded() throws Exception {
        String code = started();
        timeToPayRanOut(code, 1);
        MERCADO_PAGO.customer(code, "processed");
        jdbc.update("UPDATE booking SET status = 'EXPIRED' WHERE company_id = ? AND code = ?", companyId, code);
        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());
        assertThat(paymentOf(code)).isEqualTo("TO_REFUND");
        dashboard().andExpect(jsonPath("$.pending.doorToDoorRefunds").value(1))
                .andExpect(jsonPath("$.pending.firstDoorToDoorRefundDate").value(slot.getDate().toString()))
                .andExpect(jsonPath("$.pending.exclusiveTripRefunds").value(0));

        refund(code).andExpect(status().isCreated());

        dashboard().andExpect(jsonPath("$.pending.doorToDoorRefunds").value(0))
                .andExpect(jsonPath("$.pending.firstDoorToDoorRefundDate").isEmpty());
    }

    @Test
    void theHomePageRemindsOfCancelledBookingsPaidOnlineUntilTheyAreRefunded() throws Exception {
        paid();
        String byHand = bookSeats(1);
        collect(byHand).andExpect(status().isCreated());
        cancel(byHand);
        // One still stands and the other was collected by the company: nothing to give back from here.
        dashboard().andExpect(jsonPath("$.pending.doorToDoorCancelledPaid").value(0))
                .andExpect(jsonPath("$.pending.firstDoorToDoorCancelledPaidDate").isEmpty());

        phone = newPhone();
        String code = cancelledAfterPaying();
        dashboard().andExpect(jsonPath("$.pending.doorToDoorCancelledPaid").value(1))
                .andExpect(jsonPath("$.pending.firstDoorToDoorCancelledPaidDate").value(slot.getDate().toString()))
                .andExpect(jsonPath("$.pending.exclusiveTripCancelledPaid").value(0))
                .andExpect(jsonPath("$.pending.doorToDoorRefunds").value(0));
        mvc.perform(get("/api/v1/admin/dashboard").with(as(data.admin(data.newCompany()))))
                .andExpect(jsonPath("$.pending.doorToDoorCancelledPaid").value(0));

        refund(code).andExpect(status().isCreated());
        dashboard().andExpect(jsonPath("$.pending.doorToDoorCancelledPaid").value(0));
    }

    @Test
    void anExclusiveTripIsRefundedTheSameWay() throws Exception {
        data.exclusiveOffering(companyId);
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        String code = codeOf(client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","passengers":2,
                 "originAddress":"Rojas","destinationAddress":"Aeroparque",%s}
                """.formatted(tuesday, customer(phone))).andExpect(status().isCreated()));
        checkout(code).andExpect(status().isCreated());
        MERCADO_PAGO.customer(code, "processed");
        client.confirmPayment(code).andExpect(status().isOk());
        jdbc.update("UPDATE booking SET status = 'CANCELLED' WHERE company_id = ? AND code = ?", companyId, code);
        dashboard().andExpect(jsonPath("$.pending.exclusiveTripCancelledPaid").value(1))
                .andExpect(jsonPath("$.pending.doorToDoorCancelledPaid").value(0));
        jdbc.update("UPDATE booking SET status = 'EXPIRED' WHERE company_id = ? AND code = ?", companyId, code);
        jdbc.update("UPDATE payment SET status = 'TO_REFUND' WHERE booking_id = ?", bookingIdOf(code));
        dashboard().andExpect(jsonPath("$.pending.exclusiveTripRefunds").value(1))
                .andExpect(jsonPath("$.pending.doorToDoorRefunds").value(0));
        trips().andExpect(jsonPath("$[0].payment.refundable").value(true));

        refund(code).andExpect(status().isCreated());

        trips().andExpect(jsonPath("$[0].payment.status").value("REFUNDED"))
                .andExpect(jsonPath("$[0].payment.refundable").value(false));
    }

    @Test
    void askingForTheRefundAtOnceGivesTheMoneyBackOnlyOnce() throws Exception {
        String code = cancelledAfterPaying();
        int before = MERCADO_PAGO.refunds();
        Callable<ResultActions> refund = () -> refund(code);

        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            for (Future<ResultActions> answer : executor.invokeAll(Collections.nCopies(6, refund))) {
                assertThat(answer.get().andReturn().getResponse().getStatus()).isIn(201, 409, 422);
            }
        }

        assertThat(MERCADO_PAGO.refunds()).isEqualTo(before + 1);
        assertThat(paymentOf(code)).isEqualTo("REFUNDED");
    }

    @Test
    void aRefundInProcessIsClosedByTheNotice() throws Exception {
        String code = cancelledAfterPaying();
        MERCADO_PAGO.setSlowRefunds(true);

        refund(code).andExpect(status().isCreated()).andExpect(jsonPath("$.paymentStatus").value("APPROVED"));

        MERCADO_PAGO.customer(code, "refunded");
        notice(MERCADO_PAGO.orderOf(code)).andExpect(status().isOk());
        assertThat(paymentOf(code)).isEqualTo("REFUNDED");
        assertThat(paymentColumn(code, "refunded_by")).isEqualTo(admin.userId().toString());
    }

    @Test
    void aRefundMercadoPagoDoesNotMakeLeavesThePaymentAsItWas() throws Exception {
        String code = cancelledAfterPaying();

        MERCADO_PAGO.setWithoutBalance(true);
        refund(code).andExpect(status().isConflict());
        MERCADO_PAGO.setDown(true);
        refund(code).andExpect(status().isServiceUnavailable());
        assertThat(paymentOf(code)).isEqualTo("APPROVED");
        assertThat(paymentColumn(code, "refunded_by")).isNull();

        MERCADO_PAGO.setDown(false);
        MERCADO_PAGO.setWithoutBalance(false);
        refund(code).andExpect(status().isCreated());
    }

    @Test
    void aStandingBookingOrMoneyCollectedByHandCannotBeRefundedHere() throws Exception {
        refund(paid()).andExpect(status().isUnprocessableContent());

        phone = newPhone();
        String byHand = bookSeats(1);
        collect(byHand).andExpect(status().isCreated());
        cancel(byHand);
        refund(byHand).andExpect(status().isUnprocessableContent());
    }

    @Test
    void onlyTheCompanysAdminRefunds() throws Exception {
        String code = cancelledAfterPaying();
        Long bookingId = bookingIdOf(code);

        mvc.perform(post(REFUNDS, bookingId).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post(REFUNDS, bookingId).with(as(admin))).andExpect(status().isForbidden());
        mvc.perform(post(REFUNDS, bookingId).with(as(data.admin(data.newCompany()))).with(csrf()))
                .andExpect(status().isNotFound());
        assertThat(paymentOf(code)).isEqualTo("APPROVED");
    }

    private String cancelledAfterPaying() throws Exception {
        String code = paid();
        cancel(code);
        return code;
    }

    private void cancel(String code) throws Exception {
        mvc.perform(patch("/api/v1/admin/door-to-door-bookings/{id}", bookingIdOf(code)).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());
    }

    private ResultActions refund(String code) throws Exception {
        return mvc.perform(post(REFUNDS, bookingIdOf(code)).with(as(admin)).with(csrf()));
    }

    private ResultActions dayBookings() throws Exception {
        return mvc.perform(get("/api/v1/admin/door-to-door-bookings").param("date", slot.getDate().toString())
                .with(as(admin))).andExpect(status().isOk());
    }

    private ResultActions trips() throws Exception {
        return mvc.perform(get("/api/v1/admin/exclusive-trips").with(as(admin))).andExpect(status().isOk());
    }

    private ResultActions dashboard() throws Exception {
        return mvc.perform(get("/api/v1/admin/dashboard").with(as(admin))).andExpect(status().isOk());
    }

    private Long bookingIdOf(String code) {
        return jdbc.queryForObject("SELECT id FROM booking WHERE company_id = ? AND code = ?", Long.class,
                companyId, code);
    }

    private String paid() throws Exception {
        String code = started();
        MERCADO_PAGO.customer(code, "processed");
        client.confirmPayment(code).andExpect(status().isOk());
        return code;
    }

    private String started() throws Exception {
        String code = bookSeats(1);
        checkout(code).andExpect(status().isCreated());
        return code;
    }

    private String bookSeats(int seats) throws Exception {
        return codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), seats, customer(phone))).andExpect(status().isCreated()));
    }

    private ResultActions checkout(String code) throws Exception {
        return client.send("/bookings/" + code + "/checkouts", """
                {"email":"%s"}""".formatted(EMAIL));
    }

    private ResultActions collect(String code) throws Exception {
        Long bookingId = bookingIdOf(code);
        return mvc.perform(post("/api/v1/admin/bookings/{id}/payments", bookingId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CASH\"}"));
    }

    /** As Mercado Pago sends it: no session, no CSRF token, and the signature of the application. */
    private ResultActions notice(String orderId) throws Exception {
        return mvc.perform(post(NOTICES).param("data.id", orderId).param("type", "order")
                .header("x-request-id", "r1").header("x-signature", signature(orderId, "r1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"order\"}"));
    }

    private static String signature(String orderId, String requestId) throws Exception {
        String signed = "id:%s;request-id:%s;ts:1797900000000;".formatted(orderId.toLowerCase(), requestId);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secreto".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "ts=1797900000000,v1="
                + HexFormat.of().formatHex(mac.doFinal(signed.getBytes(StandardCharsets.UTF_8)));
    }

    private void timeToPayRanOut(String code, int minutesAgo) {
        jdbc.update("UPDATE booking SET payment_due_at = now() - make_interval(mins => ?) "
                + "WHERE company_id = ? AND code = ?", minutesAgo, companyId, code);
    }

    private int expireNow() {
        return tenantContext.runAs(companyId, expiryJob::expireCurrentCompany);
    }

    private void freeSeats(int expected) throws Exception {
        client.read("/offerings/{id}/slots", doorToDoor.getId())
                .andExpect(jsonPath("$[0].freeSeats").value(expected));
    }

    private String bookingOf(String code) {
        return jdbc.queryForObject("SELECT status FROM booking WHERE company_id = ? AND code = ?", String.class,
                companyId, code);
    }

    private String paymentOf(String code) {
        return paymentColumn(code, "status");
    }

    private String externalIdOf(String code) {
        return paymentColumn(code, "external_id");
    }

    private String paymentColumn(String code, String column) {
        return jdbc.queryForObject("SELECT p." + column + " FROM payment p JOIN booking b ON b.id = p.booking_id "
                + "WHERE b.company_id = ? AND b.code = ?", String.class, companyId, code);
    }
}
