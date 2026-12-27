package com.reservas.api.transfers.shared;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
import com.reservas.api.common.security.Sha256;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** The answer got lost and the customer sends the same request again: they get the booking already made. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class BookingRetriesTest {

    private static final int DAILY_LIMIT = 4;

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    BookingRetriesTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Slot slot;
    private PublicClient client;
    private String phone;
    private String requestId;
    private String secret;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        data.exclusiveOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 2);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
        requestId = UUID.randomUUID().toString();
        secret = newSecret();
    }

    @Test
    void doorToDoorRetryGetsTheSameBookingEvenIfItTookTheLastSeats() throws Exception {
        String code = codeOf(send("/bookings", seats(2, phone), requestId).andExpect(status().isCreated()));

        send("/bookings", seats(2, phone), requestId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.code").value(code));
        assertThat(bookings()).isOne();
    }

    @Test
    void parcelRetryGetsTheSameRequest() throws Exception {
        String code = codeOf(send("/parcels", parcel(), requestId).andExpect(status().isCreated()));

        send("/parcels", parcel(), requestId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.code").value(code)).andExpect(jsonPath("$.parcel.photoCount").value(0));
        assertThat(bookings()).isOne();
    }

    @Test
    void exclusiveTripRetryGetsTheSameTripAlthoughItsDayIsTaken() throws Exception {
        String code = codeOf(send("/exclusive-trips", exclusiveTrip(), requestId).andExpect(status().isCreated()));

        send("/exclusive-trips", exclusiveTrip(), requestId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.code").value(code));
        assertThat(bookings()).isOne();
    }

    @Test
    void bookingFromThePanelIsNotRepeatedEither() throws Exception {
        Callable<ResultActions> book = () -> mvc.perform(post("/api/v1/admin/door-to-door-bookings")
                .with(as(data.admin(companyId))).with(csrf()).header(IdempotencyKey.HEADER, requestId)
                .contentType(MediaType.APPLICATION_JSON).content(seats(1, phone)));

        String code = codeOf(book.call().andExpect(status().isCreated()));

        book.call().andExpect(status().isCreated()).andExpect(jsonPath("$.booking.code").value(code));
        assertThat(bookings()).isOne();
    }

    @Test
    void sameRequestAtTheSameTimeBooksOnce() throws Exception {
        for (Callable<ResultActions> request : Set.<Callable<ResultActions>>of(
                () -> send("/bookings", seats(1, phone), requestId),
                () -> send("/parcels", parcel(), UUID.nameUUIDFromBytes(phone.getBytes()).toString()),
                () -> send("/exclusive-trips", exclusiveTrip(), UUID.nameUUIDFromBytes(new byte[] {1}).toString()))) {
            Set<String> codes = new HashSet<>();
            try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
                for (Future<ResultActions> answer : executor.invokeAll(Collections.nCopies(5, request))) {
                    codes.add(codeOf(answer.get().andExpect(status().isCreated())));
                }
            }
            assertThat(codes).hasSize(1);
        }
        assertThat(bookings()).isEqualTo(3);
    }

    @Test
    void retriesDoNotCountTowardsTheDailyLimit() throws Exception {
        PublicClient sameIp = client.fromIp("203.0.113.50");
        for (int i = 0; i <= DAILY_LIMIT; i++) {
            sameIp.send("/parcels", parcel(), requestId, secret).andExpect(status().isCreated());
        }
        sameIp.send("/parcels", parcel(), UUID.randomUUID().toString()).andExpect(status().isCreated());
        assertThat(bookings()).isEqualTo(2);
    }

    @Test
    void anotherRequestOrNoIdentifierBooksAgain() throws Exception {
        send("/parcels", parcel(), requestId).andExpect(status().isCreated());
        send("/parcels", parcel(), UUID.randomUUID().toString()).andExpect(status().isCreated());
        client.send("/parcels", parcel()).andExpect(status().isCreated());
        client.send("/parcels", parcel()).andExpect(status().isCreated());
        assertThat(bookings()).isEqualTo(4);
    }

    @Test
    void aRetryWhoseAnswerWasLostGetsAccessToTheBooking() throws Exception {
        String code = codeOf(send("/bookings", seats(1, phone), requestId));

        // The first answer never arrived, so this browser has no cookie.
        PublicClient sameCustomer = newBrowser();
        sameCustomer.send("/bookings", seats(1, phone), requestId, secret).andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.code").value(code));
        sameCustomer.open(code).andExpect(status().isOk());
        assertThat(bookings()).isOne();
    }

    @Test
    void theIdentifierAloneNeverGivesAccessToSomeoneElsesBooking() throws Exception {
        String code = codeOf(send("/bookings", seats(1, phone), requestId));

        PublicClient stranger = newBrowser();
        // Knowing the identifier and even the phone is not enough, nor is any other secret.
        for (ResultActions attempt : List.of(
                stranger.send("/bookings", seats(1, phone), requestId),
                stranger.send("/bookings", seats(1, phone), requestId, newSecret()),
                stranger.send("/bookings", seats(1, phone), requestId, "adivinado"))) {
            attempt.andExpect(status().isConflict()).andExpect(jsonPath("$.booking").doesNotExist());
        }
        assertThat(stranger.browserKey()).isNull();
        stranger.open(code).andExpect(status().isNotFound());
        assertThat(bookings()).isOne();
    }

    @Test
    void theSecretOnlyWorksForAFewMinutes() throws Exception {
        send("/bookings", seats(1, phone), requestId).andExpect(status().isCreated());
        jdbc.update("UPDATE booking_access SET created_at = created_at - interval '11 minutes' WHERE company_id = ?",
                companyId);

        newBrowser().send("/bookings", seats(1, phone), requestId, secret).andExpect(status().isConflict());
        // The browser that already has access does not need it.
        client.send("/bookings", seats(1, phone), requestId).andExpect(status().isCreated());
    }

    @Test
    void aRequestOfThePanelNeverGivesAccessOnTheWeb() throws Exception {
        mvc.perform(post("/api/v1/admin/door-to-door-bookings").with(as(data.admin(companyId))).with(csrf())
                .header(IdempotencyKey.HEADER, requestId).contentType(MediaType.APPLICATION_JSON)
                .content(seats(1, phone))).andExpect(status().isCreated());

        send("/bookings", seats(1, phone), requestId).andExpect(status().isConflict());
    }

    @Test
    void theIdentifierMustBeAUuid() throws Exception {
        send("/bookings", seats(1, phone), "no-es-un-uuid").andExpect(status().isBadRequest());
        assertThat(bookings()).isZero();
    }

    private ResultActions send(String path, String json, String id) throws Exception {
        return client.send(path, json, id, secret);
    }

    private PublicClient newBrowser() {
        return PublicClient.of(mvc, data.slugOf(companyId));
    }

    private static String newSecret() {
        return Sha256.of(UUID.randomUUID().toString());
    }

    private int bookings() {
        return jdbc.queryForObject("select count(*) from booking where company_id = ?", Integer.class, companyId);
    }

    private String seats(int seats, String customerPhone) {
        return """
                {"slotId":%d,"seats":%d,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), seats, customer(customerPhone));
    }

    private String parcel() {
        return """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Rojas","destinationAddress":"CABA",
                 "description":"Caja","size":"SMALL","cashEnvelope":false,"senderName":"Ana",
                 "senderPhone":"2475408616","recipientName":"Luis","recipientPhone":"1155550000",%s}
                """.formatted(slot.getId(), customer(phone));
    }

    private String exclusiveTrip() {
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY)).plusWeeks(1);
        return """
                {"date":"%s","requestedTime":"08:30","originAddress":"Rojas",
                 "destinationAddress":"Ezeiza","passengers":2,%s}
                """.formatted(tuesday, customer(phone));
    }
}
