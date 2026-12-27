package com.reservas.api.payment;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.payment.service.PaymentAccountRenewalJob;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** A company connects its Mercado Pago account, keeps it working and disconnects it. */
@SpringBootTest(properties = {"app.payments.provider=mercadopago", "app.payments.mercadopago.webhook-secret=secreto"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class, ConnectedAccounts.class})
class PaymentAccountTest {

    private static final MercadoPagoStub MERCADO_PAGO = new MercadoPagoStub();
    private static final String ACCOUNT = "/api/v1/admin/company/payment-account";
    private static final String CALLBACK = "/api/v1/public/payment-account-callback";
    private static final String PASSWORD = "secure-password-1";

    private final MockMvc mvc;
    private final TestData data;
    private final ConnectedAccounts accounts;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final PaymentExpiryJob expiryJob;
    private final PaymentAccountRenewalJob renewalJob;
    private final Clock clock;

    PaymentAccountTest(MockMvc mvc, TestData data, ConnectedAccounts accounts, JdbcTemplate jdbc,
                       PasswordEncoder encoder, PaymentExpiryJob expiryJob,
                       PaymentAccountRenewalJob renewalJob, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.expiryJob = expiryJob;
        this.renewalJob = renewalJob;
        this.clock = clock;
    }

    @DynamicPropertySource
    static void mercadoPago(DynamicPropertyRegistry registry) {
        ConnectedAccounts.configure(registry, MERCADO_PAGO);
    }

    private Long companyId;
    private AuthenticatedUser admin;
    private PublicClient client;
    private MockHttpSession session;
    private Long slotId;

    @BeforeEach
    void company() {
        companyId = data.newCompany();
        admin = adminWithPassword(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        session = new MockHttpSession();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        slotId = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4).getId();
    }

    @AfterEach
    void mercadoPagoIsBack() {
        MERCADO_PAGO.setDown(false);
        MERCADO_PAGO.setSite("MLA");
    }

    // ---- Connecting

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void connectingItLetsTheCustomersPayOnline(CapturedOutput log) throws Exception {
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("CASH")));
        account().andExpect(jsonPath("$.status").value("DISCONNECTED")).andExpect(jsonPath("$.needed").value(true));
        String id = ConnectedAccounts.newAccount();

        connect(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONNECTED"))
                .andExpect(jsonPath("$.accountId").value(id)).andExpect(jsonPath("$.holder").value("CUENTA" + id))
                .andExpect(jsonPath("$.live").value(true)).andExpect(jsonPath("$.connectedBy").value(admin.name()));

        // Cash was only there for lack of another one, and it stays until the company turns it off.
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("ONLINE", "CASH")));
        String access = jdbc.queryForObject("SELECT access_token FROM payment_account WHERE company_id = ?",
                String.class, companyId);
        assertThat(access).doesNotContain("APP_USR");
        assertThat(log.getOut()).doesNotContain("APP_USR", "TG-", MercadoPagoStub.CLIENT_SECRET);
    }

    @Test
    void theProviderIsAskedWithPkceAndTheOnlyAddressItKnows() throws Exception {
        var query = UriComponentsBuilder.fromUriString(start(session, admin)).build().getQueryParams();

        assertThat(query.getFirst("client_id")).isEqualTo(MercadoPagoStub.CLIENT_ID);
        assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
        assertThat(query.getFirst("redirect_uri")).isEqualTo("http%3A%2F%2Flocalhost%3A5173%2Fapi%2Fv1%2Fpublic%2F"
                + "payment-account-callback".replace("/", "%2F"));
        assertThat(query.getFirst("state")).hasSizeGreaterThan(40);
    }

    @Test
    void itTakesThePasswordOfAnAdminAndThePermissionOfThePlatform() throws Exception {
        authorization(session, admin, "otra-clave-0000").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        mvc.perform(post(ACCOUNT + "/authorizations").with(as(data.operator(companyId))).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(password(PASSWORD))).andExpect(status().isForbidden());

        data.allowOnlinePayments(companyId, false);
        authorization(session, admin, PASSWORD).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("no está habilitado")));
    }

    /** Someone starts it in their company and makes the owner of another account accept: they get nothing. */
    @Test
    void onlyTheBrowserThatStartedItCanFinishAndOnce() throws Exception {
        String url = start(session, admin);
        String state = stateOf(url);
        String code = MERCADO_PAGO.accept(ConnectedAccounts.newAccount(), challengeOf(url));

        finish(new MockHttpSession(), admin, code, state).andExpect(status().isUnprocessableContent());
        AuthenticatedUser partner = adminWithPassword(companyId);
        MockHttpSession partners = new MockHttpSession();
        start(partners, partner);
        finish(partners, partner, code, state).andExpect(status().isUnprocessableContent());

        finish(session, admin, code, state).andExpect(status().isOk());
        finish(session, admin, code, state).andExpect(status().isUnprocessableContent());
    }

    @Test
    void aWrongAnswerSpendsTheAttempt() throws Exception {
        String url = start(session, admin);
        String code = MERCADO_PAGO.accept(ConnectedAccounts.newAccount(), challengeOf(url));

        finish(session, admin, code, "otro").andExpect(status().isUnprocessableContent());
        finish(session, admin, code, stateOf(url)).andExpect(status().isUnprocessableContent());
        account().andExpect(jsonPath("$.status").value("DISCONNECTED"));
    }

    @Test
    void anAccountCollectsForOneCompanyOnly() throws Exception {
        String id = ConnectedAccounts.newAccount();
        connect(id).andExpect(status().isOk());

        company();
        connect(id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value(containsString("ya está conectada a otra empresa")));
        account().andExpect(jsonPath("$.status").value("DISCONNECTED"));
    }

    @Test
    void anotherAccountNeedsToDisconnectTheFirstOne() throws Exception {
        String first = ConnectedAccounts.newAccount();
        connect(first).andExpect(status().isOk());
        String second = ConnectedAccounts.newAccount();

        connect(second).andExpect(status().isConflict());
        account().andExpect(jsonPath("$.accountId").value(first));

        disconnect().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISCONNECTED"));
        connect(second).andExpect(status().isOk()).andExpect(jsonPath("$.accountId").value(second));
    }

    @Test
    void anAccountOfAnotherCountryIsRejected() throws Exception {
        MERCADO_PAGO.setSite("MLB");

        connect(ConnectedAccounts.newAccount()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Argentina")));
    }

    @Test
    void whoComesBackFromTheProviderGoesToTheirCompanyAndNowhereElse() throws Exception {
        String slug = data.slugOf(companyId);

        back(slug + ".abc", "TG-1&x").andExpect(header().string("Location", "http://" + slug
                + ".localhost:5173/admin/configuracion/pagos#autorizacion=TG-1%26x&estado=" + slug + ".abc"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
        back(slug + ".abc", "").andExpect(header().string("Location", "http://" + slug
                + ".localhost:5173/admin/configuracion/pagos#conexion=cancelada"));
        for (String state : List.of(".abc", "", "attacker.example/x.abc", "@attacker.example")) {
            String location = back(state, "TG-1").andReturn().getResponse().getHeader("Location");
            assertThat(URI.create(location).getAuthority()).isEqualTo("localhost:5173");
        }
    }

    @Test
    void theAttemptRemembersTheAddressOfTheCompany() throws Exception {
        String slug = data.slugOf(companyId);
        String url = JsonPath.read(mvc.perform(post(ACCOUNT + "/authorizations").with(as(admin)).with(csrf())
                .with(request -> {
                    request.setServerName(slug + ".localhost");
                    return request;
                }).contentType(MediaType.APPLICATION_JSON).content(password(PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.url");

        assertThat(stateOf(url)).startsWith(slug + ".");
        assertThat(stateOf(start(session, admin))).startsWith(".");
    }

    // ---- Keeping it

    @Test
    void anExpiredPermissionIsRenewedInTheMiddleOfAPayment() throws Exception {
        String id = accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        MERCADO_PAGO.expireAccess(id);

        checkout(book()).andExpect(status().isCreated());

        account().andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    @Test
    void aRefreshTokenIsNeverUsedTwiceAtOnce() throws Exception {
        String id = accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        List<String> codes = List.of(book(), book(), book(), book());
        MERCADO_PAGO.expireAccess(id);
        int before = MERCADO_PAGO.renewals();
        CountDownLatch hold = MERCADO_PAGO.holdRenewals();

        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> answers = new ArrayList<>();
            for (String code : codes) {
                answers.add(executor.submit(() -> checkout(code).andReturn().getResponse().getStatus()));
            }
            Thread.sleep(1500);
            hold.countDown();
            for (Future<Integer> answer : answers) {
                assertThat(answer.get()).isIn(201, 503);
            }
        }

        assertThat(MERCADO_PAGO.renewals()).isEqualTo(before + 1);
        for (String code : codes) {
            checkout(code).andExpect(status().isCreated());
        }
    }

    @Test
    void ifTheOwnerTakesItBackNobodyPaysOnlineUntilItIsConnectedAgain() throws Exception {
        String id = ConnectedAccounts.newAccount();
        connect(id).andExpect(status().isOk());
        String code = book();
        MERCADO_PAGO.revoke(id);

        checkout(code).andExpect(status().isServiceUnavailable());

        account().andExpect(jsonPath("$.status").value("RECONNECT"));
        client.read("").andExpect(jsonPath("$.paymentMethods").value(contains("CASH")));
        client.open(code).andExpect(jsonPath("$.paymentOptions.online").value(false));
        dashboard().andExpect(jsonPath("$.pending.paymentAccountToReconnect").value(true));

        connect(id).andExpect(status().isOk());
        dashboard().andExpect(jsonPath("$.pending.paymentAccountToReconnect").value(false));
        checkout(code).andExpect(status().isCreated());
    }

    @Test
    void aProviderThatIsDownDoesNotCostTheConnection() throws Exception {
        String id = accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        expiresIn("10 days");
        MERCADO_PAGO.setDown(true);
        renewalJob.run();
        account().andExpect(jsonPath("$.status").value("CONNECTED"));

        MERCADO_PAGO.setDown(false);
        renewalJob.run();
        assertThat(jdbc.queryForObject("SELECT expires_at > now() + interval '170 days' FROM payment_account"
                + " WHERE company_id = ?", Boolean.class, companyId)).isTrue();
        checkout(book()).andExpect(status().isCreated());

        int before = MERCADO_PAGO.renewals();
        renewalJob.run();
        assertThat(MERCADO_PAGO.renewals()).isEqualTo(before);
        assertThat(id).isNotBlank();
    }

    /** A copied row, or another key in the configuration. */
    @Test
    void theTokensOfAnotherCompanyAreUnreadable() throws Exception {
        accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        Long other = data.newCompany();
        accounts.connect(MERCADO_PAGO, other, data.admin(other).userId());
        jdbc.update("""
                UPDATE payment_account SET (access_token, refresh_token) =
                    (SELECT access_token, refresh_token FROM payment_account WHERE company_id = ?)
                WHERE company_id = ?""", other, companyId);

        checkout(book()).andExpect(status().isServiceUnavailable());

        account().andExpect(jsonPath("$.status").value("RECONNECT"));
    }

    @Test
    void anotherCompanySeesNothingOfIt() throws Exception {
        accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        AuthenticatedUser stranger = adminWithPassword(data.newCompany());

        mvc.perform(get(ACCOUNT).with(as(stranger))).andExpect(jsonPath("$.status").value("DISCONNECTED"))
                .andExpect(jsonPath("$.accountId").isEmpty());
        mvc.perform(post(ACCOUNT + "/disconnections").with(as(stranger)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(password(PASSWORD)))
                .andExpect(status().isUnprocessableContent());
        account().andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    // ---- Leaving it

    @Test
    void disconnectingClosesTheOpenPaymentsAndForgetsThePermissions() throws Exception {
        accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        String code = book();
        checkout(code).andExpect(status().isCreated());

        disconnect("otra-clave-0000").andExpect(status().isUnprocessableContent());
        disconnect().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISCONNECTED"));

        assertThat(MERCADO_PAGO.statusOf(MERCADO_PAGO.orderOf(code))).isEqualTo("canceled");
        assertThat(jdbc.queryForObject("SELECT access_token IS NULL AND refresh_token IS NULL FROM payment_account"
                + " WHERE company_id = ?", Boolean.class, companyId)).isTrue();
        checkout(code).andExpect(status().isUnprocessableContent());

        // With another account the same booking starts a new payment there.
        String second = ConnectedAccounts.newAccount();
        connect(second).andExpect(status().isOk());
        checkout(code).andExpect(status().isCreated());
        assertThat(MERCADO_PAGO.accountOf(MERCADO_PAGO.orderOf(code))).isEqualTo(second);
    }

    @Test
    void withAPaymentUnderReviewOrMoneyToRefundItStaysConnected() throws Exception {
        accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        String code = book();
        checkout(code).andExpect(status().isCreated());
        MERCADO_PAGO.customer(code, "processing");
        disconnect().andExpect(status().isConflict());
        account().andExpect(jsonPath("$.status").value("CONNECTED"));

        MERCADO_PAGO.setDown(true);
        disconnect().andExpect(status().isServiceUnavailable());
        account().andExpect(jsonPath("$.status").value("CONNECTED"));
        MERCADO_PAGO.setDown(false);

        jdbc.update("UPDATE payment SET status = 'TO_REFUND' WHERE company_id = ?", companyId);
        disconnect().andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value(containsString("para devolver")));
        account().andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    @Test
    void itTellsHowManyPaidBookingsItStillAnswersFor() throws Exception {
        accounts.connect(MERCADO_PAGO, companyId, admin.userId());
        paid();
        account().andExpect(jsonPath("$.paidBookings").value(1));

        String code = paid();
        disconnect().andExpect(status().isOk());
        jdbc.update("UPDATE booking SET status = 'CANCELLED' WHERE company_id = ? AND code = ?", companyId, code);
        mvc.perform(post("/api/v1/admin/bookings/{id}/refunds", data.bookingId(companyId, code)).with(as(admin))
                .with(csrf())).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(containsString("no está conectada")));
    }

    // ---- Payments nobody could tell the end of

    @Test
    void withoutTheAccountAPlaceIsNotHeldForeverAndThePaymentIsAskedLater() throws Exception {
        String id = ConnectedAccounts.newAccount();
        connect(id).andExpect(status().isOk());
        String code = book();
        checkout(code).andExpect(status().isCreated());
        MERCADO_PAGO.customer(code, "processed");
        MERCADO_PAGO.revoke(id);

        ranOut(code, 5);
        expiryJob.run();
        assertThat(bookingOf(code)).isEqualTo("PENDING_PAYMENT");
        ranOut(code, 31);
        expiryJob.run();
        assertThat(bookingOf(code)).isEqualTo("EXPIRED");
        assertThat(paymentOf(code)).isEqualTo("EXPIRED true");

        connect(id).andExpect(status().isOk());
        expiryJob.run();
        assertThat(paymentOf(code)).isEqualTo("TO_REFUND false");
        assertThat(bookingOf(code)).isEqualTo("EXPIRED");
    }

    // ---- Helpers

    private AuthenticatedUser adminWithPassword(Long company) {
        AuthenticatedUser created = data.admin(company);
        jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", encoder.encode(PASSWORD), created.userId());
        return created;
    }

    private ResultActions account() throws Exception {
        return mvc.perform(get(ACCOUNT).with(as(admin))).andExpect(status().isOk());
    }

    private ResultActions dashboard() throws Exception {
        return mvc.perform(get("/api/v1/admin/dashboard").with(as(admin))).andExpect(status().isOk());
    }

    /** The whole way, as the browser does it. */
    private ResultActions connect(String id) throws Exception {
        String url = start(session, admin);
        return finish(session, admin, MERCADO_PAGO.accept(id, challengeOf(url)), stateOf(url));
    }

    private String start(MockHttpSession browser, AuthenticatedUser user) throws Exception {
        return JsonPath.read(authorization(browser, user, PASSWORD).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString(), "$.url");
    }

    private ResultActions authorization(MockHttpSession browser, AuthenticatedUser user, String password)
            throws Exception {
        return mvc.perform(post(ACCOUNT + "/authorizations").session(browser).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(password(password)));
    }

    private ResultActions finish(MockHttpSession browser, AuthenticatedUser user, String code, String state)
            throws Exception {
        return mvc.perform(put(ACCOUNT).session(browser).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"code":"%s","state":"%s"}""".formatted(code, state)));
    }

    private ResultActions back(String state, String code) throws Exception {
        return mvc.perform(get(CALLBACK).param("state", state).param("code", code)).andExpect(status().isSeeOther());
    }

    private ResultActions disconnect() throws Exception {
        return disconnect(PASSWORD);
    }

    private ResultActions disconnect(String password) throws Exception {
        return mvc.perform(post(ACCOUNT + "/disconnections").with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(password(password)));
    }

    private static String password(String value) {
        return """
                {"currentPassword":"%s"}""".formatted(value);
    }

    private static String stateOf(String url) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state");
    }

    private static String challengeOf(String url) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("code_challenge");
    }

    private String book() throws Exception {
        return codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA","paymentMethod":"ONLINE",%s}
                """.formatted(slotId, customer(newPhone()))).andExpect(status().isCreated()));
    }

    private String paid() throws Exception {
        String code = book();
        checkout(code).andExpect(status().isCreated());
        MERCADO_PAGO.customer(code, "processed");
        client.confirmPayment(code).andExpect(status().isOk());
        return code;
    }

    private ResultActions checkout(String code) throws Exception {
        return client.send("/bookings/" + code + "/checkouts", """
                {"email":"ana@example.com"}""");
    }

    private void expiresIn(String interval) {
        jdbc.update("UPDATE payment_account SET expires_at = now() + ?::interval WHERE company_id = ?", interval,
                companyId);
    }

    private void ranOut(String code, int minutesAgo) {
        jdbc.update("UPDATE booking SET payment_due_at = now() - make_interval(mins => ?) "
                + "WHERE company_id = ? AND code = ?", minutesAgo, companyId, code);
    }

    private String bookingOf(String code) {
        return jdbc.queryForObject("SELECT status FROM booking WHERE company_id = ? AND code = ?", String.class,
                companyId, code);
    }

    private String paymentOf(String code) {
        return jdbc.queryForObject("SELECT p.status || ' ' || p.outcome_unknown FROM payment p JOIN booking b"
                + " ON b.id = p.booking_id WHERE b.company_id = ? AND b.code = ?", String.class, companyId, code);
    }
}
