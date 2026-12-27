package com.reservas.api.core.company;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

/** Each company sets its own booking rules. They reach the bookings made from then on, never the ones already made. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class BookingRulesTest {

    private static final String RULES = "/api/v1/admin/company/booking-rules";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    BookingRulesTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Offering parcel;
    private Offering exclusive;
    private AuthenticatedUser admin;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        exclusive = data.exclusiveOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    // ------------------------------------------------------------------ rules of the company

    @Test
    void startsWithTheUsualRulesAndKeepsWhatIsSaved() throws Exception {
        mvc.perform(get(RULES).with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyBookingLimit").value(4))
                .andExpect(jsonPath("$.paymentMinutes").value(30))
                .andExpect(jsonPath("$.manualPaymentHours").value(24))
                .andExpect(jsonPath("$.cancellationNoticeHours").value(0));

        saveRules(2, 60, 48, 12).andExpect(status().isOk());
        saveRules(3, 60, 48, 12).andExpect(status().isOk());

        mvc.perform(get(RULES).with(as(admin))).andExpect(jsonPath("$.dailyBookingLimit").value(3))
                .andExpect(jsonPath("$.cancellationNoticeHours").value(12));
        client.read("").andExpect(jsonPath("$.cancellationNoticeHours").value(12));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM company_settings WHERE company_id = ?", Long.class,
                companyId)).isEqualTo(1);
    }

    /** The company the app was made for keeps working as before the rules could be changed. */
    @Test
    void theFirstCompanyKeepsItsRules() {
        assertThat(jdbc.queryForMap("""
                SELECT daily_booking_limit, payment_minutes, manual_payment_hours, cancellation_notice_hours
                FROM company_settings JOIN company ON company.id = company_id WHERE slug = 'cs-viajes-y-comisiones'"""))
                .containsEntry("daily_booking_limit", 4).containsEntry("payment_minutes", 30)
                .containsEntry("manual_payment_hours", 24).containsEntry("cancellation_notice_hours", 0);
        assertThat(jdbc.queryForList("""
                SELECT booking_window_days FROM offering JOIN company ON company.id = company_id
                WHERE slug = 'cs-viajes-y-comisiones' AND code IN ('DOOR_TO_DOOR', 'EXCLUSIVE') ORDER BY code""",
                Integer.class)).containsExactly(60, 90);
    }

    @ParameterizedTest
    @CsvSource({"0, 30, 24, 0", "21, 30, 24, 0", "4, 14, 24, 0", "4, 121, 24, 0", "4, 30, 0, 0", "4, 30, 73, 0",
            "4, 30, 24, -1", "4, 30, 24, 73", "null, null, null, null"})
    void rejectsRulesOutOfRange(String daily, String minutes, String hours, String notice) throws Exception {
        saveRules(daily, minutes, hours, notice).andExpect(status().isBadRequest());
    }

    @Test
    void theDailyLimitIsTheOneOfEachCompany() throws Exception {
        saveRules(1, 30, 24, 0);
        Slot slot = slotIn(5);
        String phone = newPhone();

        book(slot, phone, 1).andExpect(status().isCreated());
        book(slot, phone, 1).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value(containsString("límite de 1 ")));

        Long otherId = data.newCompany();
        Offering other = data.fixedPriceOffering(otherId);
        data.rate(otherId, other, "100.00", LocalDate.now(clock));
        Slot otherSlot = data.slot(otherId, other, slot.getDate(), 4);
        PublicClient otherClient = PublicClient.of(mvc, data.slugOf(otherId));
        otherClient.send("/bookings", bookingBody(otherSlot, phone, 1)).andExpect(status().isCreated());
        otherClient.send("/bookings", bookingBody(otherSlot, phone, 1)).andExpect(status().isCreated());
    }

    @Test
    void requestsAtOnceCannotPassTheLimitOfTheCompany() throws Exception {
        saveRules(2, 30, 24, 0);
        Slot slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(5), 20);
        String phone = newPhone();
        List<Future<Integer>> answers = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                answers.add(pool.submit(() -> PublicClient.of(mvc, data.slugOf(companyId))
                        .send("/bookings", bookingBody(slot, phone, 1)).andReturn().getResponse().getStatus()));
            }
        }
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> answer : answers) {
            statuses.add(answer.get());
        }
        assertThat(statuses).filteredOn(answer -> answer == 201).hasSize(2);
        assertThat(statuses).filteredOn(answer -> answer == 429).hasSize(6);
    }

    @Test
    void theTimeToPayOfAnExistingBookingDoesNotChange() throws Exception {
        saveRules(4, 60, 2, 0);
        Slot slot = slotIn(5);
        String code = codeOf(book(slot, newPhone(), 1).andExpect(status().isCreated()));
        assertThat(timeToPay(code)).isBetween(Duration.ofMinutes(58), Duration.ofMinutes(60));

        String manual = codeOf(mvc.perform(post("/api/v1/admin/door-to-door-bookings").with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(bookingBody(slot, newPhone(), 1)))
                .andExpect(status().isCreated()));
        assertThat(timeToPay(manual)).isBetween(Duration.ofMinutes(118), Duration.ofMinutes(120));

        saveRules(4, 15, 1, 0);
        assertThat(timeToPay(code)).isGreaterThan(Duration.ofMinutes(50));
    }

    // ------------------------------------------------------------------ cancelling

    @Test
    void aConfirmedBookingCanOnlyBeCancelledByTheCustomerBeforeTheNotice() throws Exception {
        saveRules(4, 30, 24, 72);
        String near = codeOf(book(slotIn(2), newPhone(), 1));
        String far = codeOf(book(slotIn(6), newPhone(), 1));
        client.open(near).andExpect(jsonPath("$.cancellation.isOver").value(false));
        client.pay(near);
        client.pay(far);

        client.open(near).andExpect(jsonPath("$.cancellation.isOver").value(true))
                .andExpect(jsonPath("$.cancellation.until").exists());
        client.changeStatus(near, "CANCELLED").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Comunicate con la empresa")));
        client.changeStatus(far, "CANCELLED").andExpect(status().isOk());

        // The company still can.
        mvc.perform(patch("/api/v1/admin/door-to-door-bookings/{id}", data.bookingId(companyId, near)).with(as(admin))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void anUnpaidBookingCanAlwaysBeCancelled() throws Exception {
        saveRules(4, 30, 24, 72);
        String code = codeOf(book(slotIn(2), newPhone(), 1));

        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());
    }

    @Test
    void theNoticeOfABookingIsTheOneItWasMadeWith() throws Exception {
        String before = codeOf(book(slotIn(2), newPhone(), 1));
        client.pay(before);
        saveRules(4, 30, 24, 72);

        client.open(before).andExpect(jsonPath("$.cancellation").value(nullValue()));
        client.changeStatus(before, "CANCELLED").andExpect(status().isOk());
    }

    @Test
    void theNoticeAlsoHoldsForExclusiveTripsAndParcels() throws Exception {
        saveRules(4, 30, 24, 72);
        LocalDate day = LocalDate.now(clock).plusDays(2);
        everyDayTakesTrips();
        String trip = codeOf(bookTrip(day.atTime(10, 0)).andExpect(status().isCreated()));
        client.pay(trip);
        client.changeStatus(trip, "CANCELLED").andExpect(status().isUnprocessableContent());

        String box = codeOf(client.send("/parcels", parcelBody(slotIn(2))).andExpect(status().isCreated()));
        mvc.perform(put("/api/v1/admin/parcels/{id}/quote", data.parcelId(companyId, box)).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":5000}")).andExpect(status().isOk());
        client.changeStatus(box, "CONFIRMED").andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellation.isOver").value(true));
        client.changeStatus(box, "CANCELLED").andExpect(status().isUnprocessableContent());
    }

    // ------------------------------------------------------------------ rules of a service

    @Test
    void aServiceIsBookedWithinItsDays() throws Exception {
        saveServiceRules(doorToDoor, 7, 0, 10).andExpect(status().isOk())
                .andExpect(jsonPath("$.windowDays").value(7));
        Slot inside = slotIn(7);
        Slot outside = slotIn(8);
        String range = "?from=" + inside.getDate() + "&to=" + outside.getDate();

        client.read("/offerings/" + doorToDoor.getId() + "/slots" + range)
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(inside.getId()));
        client.read("/offerings/" + doorToDoor.getId() + "/calendar" + range)
                .andExpect(jsonPath("$.length()").value(1));
        client.read("").andExpect(jsonPath("$.offerings[?(@.code=='DOOR_TO_DOOR')].windowDays").value(7))
                .andExpect(jsonPath("$.offerings[?(@.code=='PARCEL')].windowDays").value(7))
                .andExpect(jsonPath("$.offerings[?(@.code=='EXCLUSIVE')].windowDays").exists());
        client.read("/parcel-slots" + range).andExpect(jsonPath("$.length()").value(1));
        book(inside, newPhone(), 1).andExpect(status().isCreated());
        book(outside, newPhone(), 1).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se puede reservar hasta 7 días adelante."));
        client.send("/parcels", parcelBody(outside)).andExpect(status().isUnprocessableContent());
    }

    @Test
    void aServiceNeedsItsNotice() throws Exception {
        saveServiceRules(doorToDoor, 60, 72, 10);
        Slot soon = slotIn(2);
        Slot later = slotIn(4);

        client.read("/offerings/" + doorToDoor.getId() + "/slots")
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(later.getId()));
        book(soon, newPhone(), 1).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Hay que reservar con al menos 72 horas de anticipación."));
        client.send("/parcels", parcelBody(soon)).andExpect(status().isUnprocessableContent());
        book(later, newPhone(), 1).andExpect(status().isCreated());
    }

    @Test
    void exclusiveTripsFollowTheirOwnRules() throws Exception {
        saveServiceRules(exclusive, 10, 48, 10).andExpect(status().isOk());
        LocalDate today = LocalDate.now(clock);
        everyDayTakesTrips();

        client.read("/exclusive-trips/available-days").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value(today.plusDays(2).toString()))
                .andExpect(jsonPath("$[-1:].date").value(today.plusDays(10).toString()));
        LocalDateTime tooSoon = LocalDateTime.now(clock).plusHours(47).truncatedTo(ChronoUnit.MINUTES);
        bookTrip(tooSoon).andExpect(status().isUnprocessableContent());
        bookTrip(today.plusDays(11).atTime(9, 0)).andExpect(status().isUnprocessableContent());
        bookTrip(today.atTime(23, 59)).andExpect(status().is4xxClientError());
        bookTrip(today.plusDays(5).atTime(9, 0)).andExpect(status().isCreated());
    }

    @Test
    void seatsPerBookingAreLimited() throws Exception {
        saveServiceRules(doorToDoor, 60, 0, 2);
        Slot slot = slotIn(5);

        client.read("").andExpect(jsonPath("$.offerings[?(@.code=='DOOR_TO_DOOR')].maxSeats").value(2));
        book(slot, newPhone(), 3).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se pueden reservar hasta 2 lugares por vez."));
        book(slot, newPhone(), 2).andExpect(status().isCreated());
    }

    @Test
    void moreDaysAheadBringTheirDepartures() throws Exception {
        jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, route_id,"
                + " capacity) VALUES (?, ?, 1, '03:00', ?, 4)", companyId, doorToDoor.getId(),
                data.route(companyId, "Rojas a Capital"));
        saveServiceRules(doorToDoor, 14, 0, 10);
        assertThat(departures()).isEqualTo(2);

        saveServiceRules(doorToDoor, 28, 0, 10);
        assertThat(departures()).isEqualTo(4);
    }

    @Test
    void parcelsUseTheRulesOfDoorToDoor() throws Exception {
        saveServiceRules(parcel, 5, 0, 1).andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/admin/offerings").with(as(admin)))
                .andExpect(jsonPath("$[?(@.code=='PARCEL')].bookingRules").value(contains(nullValue())))
                .andExpect(jsonPath("$[?(@.code=='DOOR_TO_DOOR')].bookingRules.maxSeats").value(10));
    }

    @ParameterizedTest
    @CsvSource({"0, 0, 5", "91, 0, 5", "60, -1, 5", "60, 73, 5", "60, 0, 0", "60, 0, 11"})
    void rejectsServiceRulesOutOfRange(int days, int notice, int seats) throws Exception {
        saveServiceRules(doorToDoor, days, notice, seats).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ access

    @Test
    void noCompanyCanTouchTheRulesOfAnother() throws Exception {
        AuthenticatedUser stranger = data.admin(data.newCompany());
        String body = "{\"windowDays\":5,\"minNoticeHours\":0,\"maxSeats\":1}";

        mvc.perform(put("/api/v1/admin/offerings/{id}/booking-rules", doorToDoor.getId()).with(as(stranger))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNotFound());
        mvc.perform(put(RULES).with(as(stranger)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(rulesBody(1, 15, 1, 72))).andExpect(status().isOk());

        mvc.perform(get(RULES).with(as(admin))).andExpect(jsonPath("$.dailyBookingLimit").value(4));
        mvc.perform(put(RULES).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(rulesBody(1, 15, 1, 72)))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(RULES).with(as(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(rulesBody(1, 15, 1, 72))).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions saveRules(Object daily, Object minutes, Object hours, Object notice) throws Exception {
        return mvc.perform(put(RULES).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(rulesBody(daily, minutes, hours, notice)));
    }

    private static String rulesBody(Object daily, Object minutes, Object hours, Object notice) {
        return """
                {"dailyBookingLimit":%s,"paymentMinutes":%s,"manualPaymentHours":%s,"cancellationNoticeHours":%s}"""
                .formatted(daily, minutes, hours, notice);
    }

    private ResultActions saveServiceRules(Offering offering, int days, int notice, int seats) throws Exception {
        return mvc.perform(put("/api/v1/admin/offerings/{id}/booking-rules", offering.getId()).with(as(admin))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"windowDays":%d,"minNoticeHours":%d,"maxSeats":%d}""".formatted(days, notice, seats)));
    }

    private Slot slotIn(int days) {
        return data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(days), 4);
    }

    private ResultActions book(Slot slot, String phone, int seats) throws Exception {
        return client.send("/bookings", bookingBody(slot, phone, seats));
    }

    private static String bookingBody(Slot slot, String phone, int seats) {
        return """
                {%s,"slotId":%d,"seats":%d,"originAddress":"San Martín 1","destinationAddress":"Belgrano 2"}"""
                .formatted(customer(phone), slot.getId(), seats);
    }

    private ResultActions bookTrip(LocalDateTime departure) throws Exception {
        return client.send("/exclusive-trips", """
                {%s,"date":"%s","requestedTime":"%s","passengers":2,\
                "originAddress":"San Martín 1","destinationAddress":"Belgrano 2"}"""
                .formatted(customer(newPhone()), departure.toLocalDate(), departure.toLocalTime()));
    }

    private static String parcelBody(Slot slot) {
        return """
                {%s,"slotId":%d,"type":"SHIPMENT","size":"SMALL","description":"Caja","cashEnvelope":false,\
                "originAddress":"San Martín 1","destinationAddress":"Belgrano 2","senderName":"Ana",\
                "senderPhone":"2474111222","recipientName":"Juan","recipientPhone":"2474333444"}"""
                .formatted(customer(newPhone()), slot.getId());
    }

    private void everyDayTakesTrips() {
        jdbc.update("DELETE FROM offering_schedule WHERE offering_id = ?", exclusive.getId());
        for (int day = 1; day <= 7; day++) {
            jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, capacity)"
                    + " VALUES (?, ?, ?, 4)", companyId, exclusive.getId(), day);
        }
    }

    private Duration timeToPay(String code) {
        Instant due = jdbc.queryForObject("SELECT payment_due_at FROM booking WHERE company_id = ? AND code = ?",
                Timestamp.class, companyId, code).toInstant();
        return Duration.between(clock.instant(), due);
    }

    private long departures() {
        return jdbc.queryForObject("SELECT count(*) FROM slot WHERE offering_id = ?", Long.class, doorToDoor.getId());
    }
}
