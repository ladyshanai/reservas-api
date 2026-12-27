package com.reservas.api.core.bookingaccess;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.security.Sha256;
import com.reservas.api.core.bookingaccess.service.BookingAccessCleanupJob;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;
import com.reservas.api.support.TestImages;

/** Who may see and manage a booking: the code only identifies it, the private key of the browser opens it. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class BookingAccessTest {

    private static final String NOT_HERE = "No encontramos esa reserva en este dispositivo.";
    private static final String INVALID_CODE = "El código de acceso no es correcto o ya venció. Pedí uno nuevo.";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final BookingAccessCleanupJob cleanup;
    private final Clock clock;

    BookingAccessTest(MockMvc mvc, TestData data, JdbcTemplate jdbc, BookingAccessCleanupJob cleanup, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.cleanup = cleanup;
        this.clock = clock;
    }

    private Long companyId;
    private Slot slot;
    private AuthenticatedUser admin;
    private PublicClient owner;
    private PublicClient other;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 20);
        admin = data.admin(companyId);
        owner = newBrowser();
        other = newBrowser();
    }

    // ------------------------------------------------------------------ public code and private key

    @Test
    void theCodeAloneOnlyShowsServiceDateAndStatus() throws Exception {
        String code = book(owner);

        other.lookUp(code.toLowerCase()).andExpect(status().isOk())
                .andExpect(jsonPath("$", aMapWithSize(4)))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.offeringName").value("Puerta a puerta"))
                .andExpect(jsonPath("$.date").value(slot.getDate().toString()))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
        assertThat(other.browserKey()).isNull();
    }

    @Test
    void theKeyTravelsOnlyInAProtectedCookieAndOnlyItsHashIsStored() throws Exception {
        ResultActions booked = bookFrom(owner);

        String setCookie = booked.andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(cookie -> cookie.startsWith("booking_access_")).findFirst().orElseThrow();
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/");
        String key = owner.browserKey();
        assertThat(key).hasSize(43); // 256 bits
        assertThat(booked.andReturn().getResponse().getContentAsString()).doesNotContain(key);
        assertThat(jdbc.queryForObject("SELECT key_hash FROM booking_access WHERE company_id = ?", String.class,
                companyId)).isEqualTo(Sha256.of(key));
    }

    @Test
    void theOwnerSeesTheirBookingWithoutInternalIds() throws Exception {
        String code = book(owner);

        String body = owner.open(code).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.customer.name").value(PublicClient.NAME))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("\"id\"", "bookingId");
    }

    @Test
    void withoutTheKeyNothingCanBeSeenNorDone() throws Exception {
        String code = book(owner);
        // Another customer, with a valid key for a booking of their own.
        String ownCode = book(other);
        PublicClient noKey = newBrowser();
        PublicClient forged = newBrowser().holding("clave-inventada");

        for (PublicClient stranger : List.of(noKey, other, forged)) {
            for (ResultActions attempt : everythingAnOwnerCanDo(stranger, code)) {
                attempt.andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(NOT_HERE));
            }
            stranger.forget(code).andExpect(status().isNoContent()); // says nothing, and changes nothing
        }
        // The same answer as for a booking that does not exist.
        other.open("ZZZZZZZZ").andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(NOT_HERE));
        owner.open(code).andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"));
        other.open(ownCode).andExpect(status().isOk());
    }

    @Test
    void thePhoneOfTheCustomerNoLongerOpensAnything() throws Exception {
        String phone = newPhone();
        String code = codeOf(owner.send("/bookings", body(phone)));

        other.send("/booking-lookups", """
                {"code":"%s","phone":"%s"}""".formatted(code, phone)).andExpect(jsonPath("$", aMapWithSize(4)));
        other.send("/bookings/" + code + "/checkouts", """
                {"phone":"%s"}""".formatted(phone)).andExpect(status().isNotFound());
        assertThat(statusOf(code)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void aKeyIsWorthNothingInAnotherCompany() throws Exception {
        String code = book(owner);
        PublicClient outsider = PublicClient.of(mvc, data.slugOf(data.newCompany())).holding(owner.browserKey());

        outsider.lookUp(code).andExpect(status().isNotFound());
        for (ResultActions attempt : everythingAnOwnerCanDo(outsider, code)) {
            attempt.andExpect(status().isNotFound());
        }
        outsider.read("/bookings").andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
    }

    @Test
    void oneBrowserKeepsOneKeyForAllItsBookings() throws Exception {
        String first = book(owner);
        String key = owner.browserKey();
        String second = book(owner);

        assertThat(owner.browserKey()).isEqualTo(key);
        owner.read("/bookings").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", containsInAnyOrder(first, second)))
                .andExpect(jsonPath("$[0]", aMapWithSize(4)));
        newBrowser().read("/bookings").andExpect(jsonPath("$", empty()));
    }

    @Test
    void aKeyWeNeverGaveOutIsReplaced() throws Exception {
        PublicClient forged = newBrowser().holding("clave-elegida-por-un-atacante");

        String code = book(forged);

        assertThat(forged.browserKey()).isNotEqualTo("clave-elegida-por-un-atacante");
        forged.open(code).andExpect(status().isOk());
        newBrowser().holding("clave-elegida-por-un-atacante").open(code).andExpect(status().isNotFound());
    }

    @Test
    void writingNeedsTheCsrfToken() throws Exception {
        String code = book(owner);

        mvc.perform(post(owner.url("/bookings/{code}/access-codes"), code)).andExpect(status().isForbidden());
        mvc.perform(post(owner.url("/bookings/{code}/accesses"), code).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accessCode\":\"ABCDEFGH\"}")).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ end of the access

    @Test
    void eachBookingEndsOnItsOwnThirtyDaysAfterItsTrip() throws Exception {
        String old = book(owner);
        String recent = book(owner);
        tripWas(old, 31);
        tripWas(recent, 30);

        owner.open(old).andExpect(status().isNotFound());
        owner.changeStatus(old, "CANCELLED").andExpect(status().isNotFound());
        owner.askAccessCode(old).andExpect(status().isNotFound());
        owner.open(recent).andExpect(status().isOk());
        owner.read("/bookings").andExpect(jsonPath("$[*].code", containsInAnyOrder(recent)));
        issueByCompany(admin, old, false).andExpect(status().isUnprocessableContent());
    }

    @Test
    void theNightlyCleanupDeletesWhatEndedAndWritesItDown() throws Exception {
        String old = book(owner);
        String recent = book(owner);
        owner.askAccessCode(recent).andExpect(status().isCreated());
        codeExpires(recent);
        tripWas(old, 31);

        cleanup.run();

        assertThat(accessesOf(old)).isZero();
        assertThat(accessesOf(recent)).isOne();
        assertThat(eventsOf(old)).containsExactly("ACCESS_GRANTED", "ACCESS_EXPIRED");
        assertThat(eventsOf(recent)).containsExactly("ACCESS_GRANTED", "CODE_ISSUED", "CODE_EXPIRED");
    }

    @Test
    void forgettingABookingRevokesOnlyThatOneAndOnlyHere() throws Exception {
        String forgotten = book(owner);
        String kept = book(owner);
        redeemOn(other, forgotten);
        String key = owner.browserKey();

        owner.forget(forgotten).andExpect(status().isNoContent());

        owner.open(forgotten).andExpect(status().isNotFound());
        owner.open(kept).andExpect(status().isOk());
        other.open(forgotten).andExpect(status().isOk());
        // Revoked in the backend: a copy of the cookie does not open it either.
        newBrowser().holding(key).open(forgotten).andExpect(status().isNotFound());
        owner.forget(forgotten).andExpect(status().isNoContent());
        assertThat(eventsOf(forgotten)).containsOnlyOnce("ACCESS_REVOKED");
    }

    // ------------------------------------------------------------------ access codes

    @Test
    void theCustomerUsesTheirBookingOnAnotherDevice() throws Exception {
        String code = book(owner);

        ResultActions issued = owner.askAccessCode(code).andExpect(status().isCreated());
        assertThat(expiryOf(issued)).isCloseTo(clock.instant().plus(10, ChronoUnit.MINUTES),
                within(1, ChronoUnit.MINUTES));
        String accessCode = accessCodeOf(issued);
        // As a person types it.
        other.redeem(code, accessCode.substring(0, 4).toLowerCase() + " " + accessCode.substring(4))
                .andExpect(status().isNoContent());

        other.open(code).andExpect(status().isOk());
        other.changeStatus(code, "CANCELLED").andExpect(status().isOk());
        owner.open(code).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        assertThat(other.browserKey()).isNotEqualTo(owner.browserKey());
        assertThat(eventsOf(code)).containsExactly("ACCESS_GRANTED", "CODE_ISSUED", "CODE_USED", "ACCESS_GRANTED");
    }

    @Test
    void anAccessCodeIsStoredHashedAndWorksOnce() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(owner.askAccessCode(code));
        assertThat(jdbc.queryForObject("SELECT code_hash FROM booking_access_code WHERE company_id = ?",
                String.class, companyId)).startsWith("{bcrypt}").doesNotContain(accessCode);

        other.redeem(code, accessCode).andExpect(status().isNoContent());

        PublicClient third = newBrowser();
        third.redeem(code, accessCode).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(INVALID_CODE));
        third.open(code).andExpect(status().isNotFound());
    }

    @Test
    void usedByManyAtOnceItLetsOnlyOneIn() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(owner.askAccessCode(code));

        List<Integer> answers = atOnce(8, i -> newBrowser().fromIp("192.0.2." + (100 + i)).redeem(code, accessCode));

        assertThat(answers).containsOnlyOnce(204);
        assertThat(answers.stream().filter(answer -> answer != 204)).containsOnly(422);
        assertThat(accessesOf(code)).isEqualTo(2);
    }

    @Test
    void anExpiredOrReplacedCodeDoesNotWork() throws Exception {
        String code = book(owner);
        String replaced = accessCodeOf(owner.askAccessCode(code));
        String expired = accessCodeOf(owner.askAccessCode(code));
        other.redeem(code, replaced).andExpect(status().isUnprocessableContent());

        codeExpires(code);
        other.redeem(code, expired).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(INVALID_CODE));
        assertThat(other.browserKey()).isNull();
    }

    @Test
    void theCodeOfOneBookingDoesNotOpenAnother() throws Exception {
        String mine = book(other);
        String theirs = book(owner);
        String accessCode = accessCodeOf(other.askAccessCode(mine));

        other.redeem(theirs, accessCode).andExpect(status().isUnprocessableContent());
        other.open(theirs).andExpect(status().isNotFound());
    }

    @Test
    void theCompanyGivesAccessToAnOldBookingWithoutOne() throws Exception {
        String code = book(owner);
        jdbc.update("DELETE FROM booking_access WHERE company_id = ?", companyId); // made before V16
        owner.open(code).andExpect(status().isNotFound());

        ResultActions issued = issueByCompany(admin, code, false).andExpect(status().isCreated());
        assertThat(expiryOf(issued)).isCloseTo(clock.instant().plus(30, ChronoUnit.MINUTES),
                within(1, ChronoUnit.MINUTES));
        owner.redeem(code, accessCodeOf(issued)).andExpect(status().isNoContent());

        owner.open(code).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT user_id FROM booking_access_event WHERE company_id = ?"
                + " AND type = 'CODE_ISSUED'", Long.class, companyId)).isEqualTo(admin.userId());
    }

    @Test
    void afterLosingTheDeviceThePreviousAccessesEndAtOnce() throws Exception {
        String code = book(owner);
        String untouched = book(owner);
        String codeOfTheThief = accessCodeOf(owner.askAccessCode(code));

        String accessCode = accessCodeOf(issueByCompany(admin, code, true));

        owner.open(code).andExpect(status().isNotFound());
        owner.open(untouched).andExpect(status().isOk());
        newBrowser().redeem(code, codeOfTheThief).andExpect(status().isUnprocessableContent());
        other.redeem(code, accessCode).andExpect(status().isNoContent());
        other.open(code).andExpect(status().isOk());
        assertThat(eventsOf(code)).containsExactly("ACCESS_GRANTED", "CODE_ISSUED", "ACCESS_REVOKED", "CODE_REVOKED",
                "CODE_ISSUED", "CODE_USED", "ACCESS_GRANTED");
    }

    @Test
    void onlyTheAdminOfTheCompanyIssuesCodes() throws Exception {
        String code = book(owner);

        issueByCompany(data.admin(data.newCompany()), code, true).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/bookings/{id}/access-codes", data.bookingId(companyId, code)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"revokePrevious\":true}"))
                .andExpect(status().isUnauthorized());
        owner.open(code).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ guessing

    @Test
    void fiveWrongTriesBlockThatConnectionButNeverTheCustomer() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(owner.askAccessCode(code));
        PublicClient guesser = newBrowser().fromIp("192.0.2.90");
        for (int i = 0; i < 5; i++) {
            guesser.redeem(code, "ABCDEFGH").andExpect(status().isUnprocessableContent());
        }

        guesser.redeem(code, accessCode).andExpect(status().isTooManyRequests());
        owner.fromIp("192.0.2.90").open(code).andExpect(status().isOk());
        other.fromIp("192.0.2.91").redeem(code, accessCode).andExpect(status().isNoContent());
        // Even from the same connection, a new code starts from zero.
        guesser.redeem(code, accessCodeOf(owner.askAccessCode(code))).andExpect(status().isNoContent());
    }

    @Test
    void manyTriesAtOnceNeverGetMoreThanFive() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(owner.askAccessCode(code));

        List<Integer> answers = atOnce(40, i -> newBrowser().fromIp("192.0.2.92").redeem(code, "ABCDEFGH"));

        assertThat(answers.stream().filter(answer -> answer == 422)).hasSize(5);
        assertThat(answers.stream().filter(answer -> answer == 429)).hasSize(35);
        newBrowser().fromIp("192.0.2.92").redeem(code, accessCode).andExpect(status().isTooManyRequests());
        other.fromIp("192.0.2.93").redeem(code, accessCode).andExpect(status().isNoContent());
    }

    @Test
    void theFifthTryStillCounts() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(owner.askAccessCode(code));
        for (int i = 0; i < 4; i++) {
            other.redeem(code, "ABCDEFGH").andExpect(status().isUnprocessableContent());
        }

        other.redeem(code, accessCode).andExpect(status().isNoContent());
        other.open(code).andExpect(status().isOk());
    }

    @Test
    void theBlockEndsOnItsOwnAndInsistingDoesNotMakeItLonger() throws Exception {
        String code = book(owner);
        String accessCode = accessCodeOf(issueByCompany(admin, code, false));
        PublicClient customer = newBrowser().fromIp("192.0.2.94");
        block(customer, code);
        String key = Sha256.of("accessCodeAttemptQuota|%d|%d|%d|192.0.2.94".formatted(companyId,
                data.bookingId(companyId, code), jdbc.queryForObject(
                        "SELECT id FROM booking_access_code WHERE company_id = ?", Long.class, companyId)));
        Instant end = blockedUntil(key);
        assertThat(end).isCloseTo(clock.instant().plus(15, ChronoUnit.MINUTES), within(1, ChronoUnit.MINUTES));

        customer.redeem(code, accessCode).andExpect(status().isTooManyRequests());
        assertThat(blockedUntil(key)).isEqualTo(end);

        jdbc.update("UPDATE failed_attempt SET expires_at = ?::timestamptz WHERE key_hash = ?",
                clock.instant().toString(), key);
        customer.redeem(code, accessCode).andExpect(status().isNoContent());
    }

    @Test
    void aBlockOnOneBookingReachesNoOtherBookingNorCompany() throws Exception {
        String blocked = book(owner);
        String free = book(owner);
        owner.askAccessCode(blocked).andExpect(status().isCreated());
        String accessCode = accessCodeOf(owner.askAccessCode(free));
        block(newBrowser().fromIp("192.0.2.96"), blocked);

        other.fromIp("192.0.2.96").redeem(free, accessCode).andExpect(status().isNoContent());

        setUp(); // another company, same connection
        String theirs = book(owner);
        other.fromIp("192.0.2.96").redeem(theirs, accessCodeOf(owner.askAccessCode(theirs)))
                .andExpect(status().isNoContent());
    }

    @Test
    void theAttemptsAreStoredWithoutSayingWhose() throws Exception {
        PublicClient guesser = newBrowser().fromIp("192.0.2.95");
        guesser.lookUp("ZZZZZZZZ").andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT failures FROM failed_attempt WHERE key_hash = ?", Integer.class,
                Sha256.of("bookingLookupAttemptQuota|" + companyId + "|192.0.2.95"))).isOne();
    }

    // ------------------------------------------------------------------ looking for bookings of others

    @Test
    void manyLookupsAtOnceNeverGetMoreThanTenGuesses() throws Exception {
        String code = book(owner);

        List<Integer> answers = atOnce(40, i -> newBrowser().fromIp("192.0.2.110").lookUp("ABCDEFGH"));

        assertThat(answers.stream().filter(answer -> answer == 404)).hasSize(10);
        assertThat(answers.stream().filter(answer -> answer == 429)).hasSize(30);
        // Blocked, a code that exists and one that does not get the same answer.
        newBrowser().fromIp("192.0.2.110").lookUp(code).andExpect(status().isTooManyRequests());
        // Everyone else goes on, and so does the owner from that very connection.
        other.fromIp("192.0.2.111").lookUp(code).andExpect(status().isOk());
        owner.fromIp("192.0.2.110").open(code).andExpect(status().isOk());
    }

    @Test
    void lookingAtRealBookingsUsesUpNothingAndForgivesNothing() throws Exception {
        String code = book(owner);
        PublicClient browser = newBrowser().fromIp("192.0.2.112");
        for (int i = 0; i < 9; i++) {
            browser.lookUp("ABCDEFGH").andExpect(status().isNotFound());
        }

        for (int i = 0; i < 12; i++) {
            browser.lookUp(code).andExpect(status().isOk());
        }

        browser.lookUp("ABCDEFGH").andExpect(status().isNotFound());
        browser.lookUp(code).andExpect(status().isTooManyRequests());
    }

    @Test
    void theLookupBlockEndsOnItsOwnAndStaysInItsCompany() throws Exception {
        String code = book(owner);
        PublicClient browser = newBrowser().fromIp("192.0.2.113");
        for (int i = 0; i < 10; i++) {
            browser.lookUp("ABCDEFGH").andExpect(status().isNotFound());
        }
        browser.lookUp(code).andExpect(status().isTooManyRequests());
        String key = Sha256.of("bookingLookupAttemptQuota|" + companyId + "|192.0.2.113");

        jdbc.update("UPDATE failed_attempt SET expires_at = ?::timestamptz WHERE key_hash = ?",
                clock.instant().toString(), key);
        browser.lookUp(code).andExpect(status().isOk());

        for (int i = 0; i < 10; i++) {
            browser.lookUp("ABCDEFGH").andExpect(status().isNotFound());
        }
        setUp(); // another company, same connection
        newBrowser().fromIp("192.0.2.113").lookUp(book(owner)).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ helpers

    private List<ResultActions> everythingAnOwnerCanDo(PublicClient browser, String code) throws Exception {
        return List.of(browser.open(code), browser.changeStatus(code, "CANCELLED"), browser.startCheckout(code),
                browser.confirmPayment(code), browser.askAccessCode(code),
                browser.uploadPhoto(code, new MockMultipartFile("photo", TestImages.png())));
    }

    /** Statuses of the answers, all asked at the same time. */
    private static List<Integer> atOnce(int times, IntRequest request) throws Exception {
        List<Callable<Integer>> calls = IntStream.range(0, times).<Callable<Integer>>mapToObj(
                i -> () -> request.send(i).andReturn().getResponse().getStatus()).toList();
        try (ExecutorService executor = Executors.newFixedThreadPool(times)) {
            return executor.invokeAll(calls).stream().map(Future::resultNow).toList();
        }
    }

    @FunctionalInterface
    private interface IntRequest {
        ResultActions send(int index) throws Exception;
    }

    private static void block(PublicClient browser, String code) throws Exception {
        for (int i = 0; i < 5; i++) {
            browser.redeem(code, "ABCDEFGH").andExpect(status().isUnprocessableContent());
        }
        browser.redeem(code, "ABCDEFGH").andExpect(status().isTooManyRequests());
    }

    private Instant blockedUntil(String key) {
        return jdbc.queryForObject("SELECT expires_at FROM failed_attempt WHERE key_hash = ?", Timestamp.class, key)
                .toInstant();
    }

    private PublicClient newBrowser() {
        return PublicClient.of(mvc, data.slugOf(companyId));
    }

    private String book(PublicClient browser) throws Exception {
        return codeOf(bookFrom(browser));
    }

    private ResultActions bookFrom(PublicClient browser) throws Exception {
        return browser.send("/bookings", body(newPhone())).andExpect(status().isCreated());
    }

    private String body(String phone) {
        return """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), customer(phone));
    }

    private void redeemOn(PublicClient browser, String code) throws Exception {
        browser.redeem(code, accessCodeOf(owner.askAccessCode(code))).andExpect(status().isNoContent());
    }

    private ResultActions issueByCompany(AuthenticatedUser user, String code, boolean revokePrevious)
            throws Exception {
        return mvc.perform(post("/api/v1/admin/bookings/{id}/access-codes", data.bookingId(companyId, code))
                .with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"revokePrevious\":%s}".formatted(revokePrevious)));
    }

    private static String accessCodeOf(ResultActions issued) throws Exception {
        return JsonPath.read(issued.andReturn().getResponse().getContentAsString(), "$.accessCode");
    }

    private static Instant expiryOf(ResultActions issued) throws Exception {
        return Instant.parse(JsonPath.read(issued.andReturn().getResponse().getContentAsString(), "$.expiresAt"));
    }

    private void tripWas(String code, int daysAgo) {
        jdbc.update("UPDATE booking SET booking_date = ? WHERE id = ?", LocalDate.now(clock).minusDays(daysAgo),
                data.bookingId(companyId, code));
    }

    private void codeExpires(String code) {
        jdbc.update("UPDATE booking_access_code SET expires_at = now() - interval '1 second' WHERE booking_id = ?",
                data.bookingId(companyId, code));
    }

    private String statusOf(String code) {
        return jdbc.queryForObject("SELECT status FROM booking WHERE id = ?", String.class,
                data.bookingId(companyId, code));
    }

    private int accessesOf(String code) {
        return jdbc.queryForObject("SELECT count(*) FROM booking_access WHERE booking_id = ?", Integer.class,
                data.bookingId(companyId, code));
    }

    private List<String> eventsOf(String code) {
        return jdbc.queryForList("SELECT type FROM booking_access_event WHERE booking_id = ? ORDER BY id",
                String.class, data.bookingId(companyId, code));
    }
}
