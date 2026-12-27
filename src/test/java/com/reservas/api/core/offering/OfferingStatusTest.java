package com.reservas.api.core.offering;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.payment.service.PaymentLedger;
import com.reservas.api.payment.port.PaymentGateway.PaymentOutcome;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Each company turns its services on and off, without leaving any customer half way. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class OfferingStatusTest {

    private static final String OFFERINGS = "/api/v1/admin/offerings";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;
    private final TenantContext tenantContext;
    private final PaymentLedger ledger;

    OfferingStatusTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc, TenantContext tenantContext,
                       PaymentLedger ledger) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
        this.tenantContext = tenantContext;
        this.ledger = ledger;
    }

    private LocalDate day;
    private Long companyId;
    private Offering doorToDoor;
    private Offering parcel;
    private Offering exclusive;
    private Slot slot;
    private AuthenticatedUser admin;
    private PublicClient client;

    /** A company with the three services, like CS Viajes y Comisiones. */
    @BeforeEach
    void setUp() {
        day = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        exclusive = data.exclusiveOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        slot = data.slot(companyId, doorToDoor, day, 20);
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    // ------------------------------------------------------------------ companies with different services

    @Test
    void eachCompanyOnlyAnswersForTheServicesItHas() throws Exception {
        Long onlyDoorToDoor = data.newCompany();
        Offering itsDoorToDoor = data.fixedPriceOffering(onlyDoorToDoor);
        Slot itsSlot = data.slot(onlyDoorToDoor, itsDoorToDoor, day, 4);
        PublicClient a = PublicClient.of(mvc, data.slugOf(onlyDoorToDoor));
        AuthenticatedUser adminA = data.admin(onlyDoorToDoor);
        Long onlyExclusive = data.newCompany();
        data.exclusiveOffering(onlyExclusive);
        PublicClient b = PublicClient.of(mvc, data.slugOf(onlyExclusive));
        AuthenticatedUser adminB = data.admin(onlyExclusive);

        a.read("").andExpect(jsonPath("$.offerings.length()").value(1));
        a.read("/offerings/{id}/slots", itsDoorToDoor.getId()).andExpect(status().isOk());
        a.read("/parcel-slots").andExpect(status().isNotFound());
        a.send("/parcels", parcelBody(itsSlot.getId())).andExpect(status().isNotFound());
        a.read("/exclusive-trips/available-days").andExpect(status().isNotFound());
        a.send("/exclusive-trips", tripBody(day)).andExpect(status().isNotFound());
        read(adminA, "/api/v1/admin/door-to-door-bookings?date=" + day).andExpect(status().isOk());
        read(adminA, "/api/v1/admin/parcels").andExpect(status().isNotFound());
        read(adminA, "/api/v1/admin/exclusive-trips").andExpect(status().isNotFound());

        b.read("/exclusive-trips/available-days").andExpect(status().isOk());
        b.send("/exclusive-trips", tripBody(day)).andExpect(status().isCreated());
        b.read("/parcel-slots").andExpect(status().isNotFound());
        read(adminB, "/api/v1/admin/exclusive-trips").andExpect(status().isOk());
        read(adminB, "/api/v1/admin/door-to-door-bookings?date=" + day).andExpect(status().isNotFound());
        read(adminB, "/api/v1/admin/dashboard").andExpect(status().isOk());
        read(adminB, "/api/v1/admin/agenda?date=" + day).andExpect(status().isOk())
                .andExpect(jsonPath("$.exclusiveTrips.length()").value(1));
    }

    @Test
    void noCompanySeesNorChangesTheServicesOfAnother() throws Exception {
        AuthenticatedUser stranger = data.admin(data.newCompany());

        read(stranger, OFFERINGS).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        change(stranger, parcel, "CLOSING").andExpect(status().isNotFound());
        assertThat(statusOf(parcel)).isEqualTo("ENABLED");
        mvc.perform(get(OFFERINGS)).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.patch(OFFERINGS + "/{id}", parcel.getId()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSING\"}"))
                .andExpect(status().isForbidden()); // without the CSRF token
    }

    // ------------------------------------------------------------------ closing

    @Test
    void closingTakesNoNewBookingsButFinishesTheOnesItHas() throws Exception {
        String waiting = codeOf(bookTrip(day).andExpect(status().isCreated()));
        String other = codeOf(bookTrip(day.plusDays(2)).andExpect(status().isCreated()));

        change(exclusive, "CLOSING").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSING"))
                .andExpect(jsonPath("$.unfinishedBookings").value(2));

        client.read("").andExpect(jsonPath("$.offerings[?(@.code=='EXCLUSIVE')]").isEmpty());
        client.read("/offerings").andExpect(jsonPath("$[?(@.code=='EXCLUSIVE')]").isEmpty());
        client.read("/exclusive-trips/available-days").andExpect(status().isNotFound());
        client.read("/exclusive-trips/calendar?from={d}&to={d}", day, day).andExpect(status().isNotFound());
        client.read("/offerings/{id}/rates", exclusive.getId()).andExpect(status().isNotFound());
        bookTrip(day.plusDays(4)).andExpect(status().isNotFound());

        client.pay(waiting).andExpect(jsonPath("$.status").value("CONFIRMED"));
        client.changeStatus(other, "CANCELLED").andExpect(status().isOk());
        read(admin, "/api/v1/admin/exclusive-trips").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        read(admin, OFFERINGS + "/" + exclusive.getId() + "/rates").andExpect(status().isOk());
    }

    @Test
    void whileClosingACustomerAcceptsTheirQuoteAndTheCompanyMakesNoNewOnes() throws Exception {
        String code = codeOf(client.send("/parcels", parcelBody(slot.getId())).andExpect(status().isCreated()));
        change(parcel, "CLOSING").andExpect(status().isOk());

        client.read("/parcel-slots").andExpect(status().isNotFound());
        client.send("/parcels", parcelBody(slot.getId())).andExpect(status().isNotFound());
        mvc.perform(MockMvcRequestBuilders
                        .put("/api/v1/admin/parcels/{id}/quote", data.parcelId(companyId, code)).with(as(admin))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"price\":5000}"))
                .andExpect(status().isOk());
        client.changeStatus(code, "CONFIRMED").andExpect(status().isOk());
        change(parcel, "DISABLED").andExpect(status().isConflict());
    }

    @Test
    void theCompanyCannotBookByHandWhileClosing() throws Exception {
        disableParcels();
        change(doorToDoor, "CLOSING").andExpect(status().isOk());

        mvc.perform(post("/api/v1/admin/door-to-door-bookings").with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(seatBody()))
                .andExpect(status().isNotFound());
        client.send("/bookings", seatBody()).andExpect(status().isNotFound());
        client.read("/offerings/{id}/slots", doorToDoor.getId()).andExpect(status().isNotFound());
    }

    @Test
    void aRepeatedRequestStillGetsTheBookingItAlreadyMade() throws Exception {
        String requestId = UUID.randomUUID().toString();
        String body = tripBody(day);
        String code = codeOf(client.send("/exclusive-trips", body, requestId).andExpect(status().isCreated()));
        change(exclusive, "CLOSING").andExpect(status().isOk());

        assertThat(codeOf(client.send("/exclusive-trips", body, requestId).andExpect(status().isCreated())))
                .isEqualTo(code);
    }

    @Test
    void doorToDoorStaysWhileParcelsTravelOnIt() throws Exception {
        change(doorToDoor, "CLOSING").andExpect(status().isConflict());
        change(parcel, "CLOSING").andExpect(status().isOk());
        change(doorToDoor, "CLOSING").andExpect(status().isConflict());
        change(parcel, "DISABLED").andExpect(status().isOk());
        change(doorToDoor, "CLOSING").andExpect(status().isOk());

        change(parcel, "ENABLED").andExpect(status().isUnprocessableContent());
        change(doorToDoor, "ENABLED").andExpect(status().isOk());
        change(parcel, "ENABLED").andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ disabling

    @Test
    void itAlwaysClosesBeforeBeingDisabled() throws Exception {
        change(exclusive, "DISABLED").andExpect(status().isUnprocessableContent());
        assertThat(statusOf(exclusive)).isEqualTo("ENABLED");

        change(exclusive, "CLOSING").andExpect(status().isOk());
        change(exclusive, "CLOSING").andExpect(status().isOk());
        change(exclusive, "DISABLED").andExpect(status().isOk());
        change(exclusive, "CLOSING").andExpect(status().isUnprocessableContent());
        mvc.perform(MockMvcRequestBuilders.patch(OFFERINGS + "/{id}", exclusive.getId()).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OTRO\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void itIsNotDisabledWithBookingsOrMoneyPending() throws Exception {
        String code = codeOf(bookTrip(day).andExpect(status().isCreated()));
        client.pay(code);
        change(exclusive, "CLOSING").andExpect(status().isOk());

        change(exclusive, "DISABLED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.unfinishedBookings").value(1))
                .andExpect(jsonPath("$.owedRefunds").value(0));
        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());
        jdbc.update("UPDATE payment SET status = 'TO_REFUND' WHERE booking_id = ?", data.bookingId(companyId, code));
        change(exclusive, "DISABLED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.unfinishedBookings").value(0))
                .andExpect(jsonPath("$.owedRefunds").value(1));

        // Cancelled and paid in time: refunding it is up to the company, so it is only told about it.
        jdbc.update("UPDATE payment SET status = 'APPROVED' WHERE booking_id = ?", data.bookingId(companyId, code));
        change(exclusive, "DISABLED").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"))
                .andExpect(jsonPath("$.cancelledAndPaid").value(1));
    }

    @Test
    void aPaidSeatOfADepartureThatAlreadyLeftDoesNotHoldTheServiceBack() throws Exception {
        disableParcels();
        String code = codeOf(client.send("/bookings", seatBody()).andExpect(status().isCreated()));
        client.pay(code);
        change(doorToDoor, "CLOSING").andExpect(status().isOk())
                .andExpect(jsonPath("$.unfinishedBookings").value(1));

        jdbc.update("UPDATE booking SET booking_date = ? WHERE code = ?", LocalDate.now(clock).minusDays(1), code);

        change(doorToDoor, "DISABLED").andExpect(status().isOk());
    }

    @Test
    void disabledItDoesNotExistInThePanelButCustomersKeepTheirBooking() throws Exception {
        String code = codeOf(client.send("/bookings", seatBody()).andExpect(status().isCreated()));
        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());
        String parcelCode = codeOf(client.send("/parcels", parcelBody(slot.getId())));
        client.changeStatus(parcelCode, "CANCELLED").andExpect(status().isOk());
        Long scheduleId = longAt(send(admin, OFFERINGS + "/" + doorToDoor.getId() + "/schedules", """
                {"dayOfWeek":1,"departureTime":"05:00","capacity":4}""")
                .andExpect(status().isCreated()), "$.id");
        Long blockId = longAt(send(admin, "/api/v1/admin/blocked-periods", """
                {"offeringId":%d,"startDate":"%s","endDate":"%s","reason":"Feriado"}"""
                .formatted(doorToDoor.getId(), day.plusDays(1), day.plusDays(1))).andExpect(status().isCreated()), "$.id");
        disableParcels();
        change(doorToDoor, "CLOSING").andExpect(status().isOk());
        change(doorToDoor, "DISABLED").andExpect(status().isOk());

        String offering = OFFERINGS + "/" + doorToDoor.getId();
        for (String path : List.of("/api/v1/admin/door-to-door-bookings?date=" + day,
                "/api/v1/admin/door-to-door-bookings/days?from=" + day + "&to=" + day, offering + "/schedules",
                offering + "/rates", "/api/v1/admin/schedules/" + scheduleId + "/affected-bookings",
                "/api/v1/admin/parcels", "/api/v1/admin/parcels/1", "/api/v1/admin/parcels/1/photos/1")) {
            read(admin, path).andExpect(status().isNotFound());
        }
        send(admin, "/api/v1/admin/parcel-searches", "{\"page\":0,\"size\":5}").andExpect(status().isNotFound());
        send(admin, offering + "/rates", """
                {"amount":100,"validFrom":"%s"}""".formatted(day)).andExpect(status().isNotFound());
        patch(admin, "/api/v1/admin/schedules/" + scheduleId, "{\"active\":false}").andExpect(status().isNotFound());
        patch(admin, "/api/v1/admin/slots/" + slot.getId(), "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isNotFound());
        read(admin, "/api/v1/admin/blocked-periods").andExpect(jsonPath("$.length()").value(0));
        mvc.perform(MockMvcRequestBuilders
                .delete("/api/v1/admin/blocked-periods/{id}", blockId).with(as(admin)).with(csrf()))
                .andExpect(status().isNotFound());
        read(admin, "/api/v1/admin/agenda?date=" + day).andExpect(jsonPath("$.slots.length()").value(0));
        read(admin, "/api/v1/admin/dashboard").andExpect(status().isOk());

        client.open(code).andExpect(status().isOk()).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        client.open(parcelCode).andExpect(status().isOk());
        client.lookUp(code).andExpect(status().isOk());

        // Back as it was, with its schedules, its blocked days and the slots it missed.
        change(doorToDoor, "ENABLED").andExpect(status().isOk());
        read(admin, offering + "/schedules").andExpect(jsonPath("$.length()").value(1));
        read(admin, "/api/v1/admin/blocked-periods").andExpect(jsonPath("$.length()").value(1));
        client.read("/offerings/{id}/slots", doorToDoor.getId()).andExpect(status().isOk());
    }

    @Test
    void enablingAgainGeneratesTheMissingSlots() throws Exception {
        disableParcels();
        change(doorToDoor, "CLOSING").andExpect(status().isOk());
        send(admin, OFFERINGS + "/" + doorToDoor.getId() + "/schedules", """
                {"dayOfWeek":1,"departureTime":"05:00","capacity":4}""")
                .andExpect(status().isCreated());
        assertThat(slotsOf(doorToDoor)).isEqualTo(1);

        change(doorToDoor, "ENABLED").andExpect(status().isOk());

        assertThat(slotsOf(doorToDoor)).isGreaterThan(1);
    }

    @Test
    void aPaymentThatComesLateBringsTheServiceBackToClosing() throws Exception {
        String code = codeOf(bookTrip(day).andExpect(status().isCreated()));
        client.startCheckout(code).andExpect(status().isCreated());
        Long bookingId = data.bookingId(companyId, code);
        jdbc.update("UPDATE booking SET status = 'EXPIRED' WHERE id = ?", bookingId);
        change(exclusive, "CLOSING").andExpect(status().isOk());
        change(exclusive, "DISABLED").andExpect(status().isOk());

        settle(bookingId);

        assertThat(statusOf(exclusive)).isEqualTo("CLOSING");
        read(admin, OFFERINGS).andExpect(jsonPath("$[?(@.code=='EXCLUSIVE')].owedRefunds").value(1));
        change(exclusive, "DISABLED").andExpect(status().isConflict());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void eachChangeIsLoggedWithInternalIdsOnly(CapturedOutput log) throws Exception {
        change(exclusive, "CLOSING").andExpect(status().isOk());

        assertThat(log.getOut()).contains("Servicio %d de la empresa %d: pasó de ENABLED a CLOSING por el usuario %d."
                .formatted(exclusive.getId(), companyId, admin.userId()));
    }

    // ------------------------------------------------------------------ at the same time

    /** Whatever goes first, a service never ends up disabled with a booking to finish. */
    @RepeatedTest(5)
    void noBookingSlipsInWhileItIsClosed() throws Exception {
        disableParcels();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> PublicClient.of(mvc, data.slugOf(companyId)).send("/bookings", seatBody())
                    .andReturn().getResponse().getStatus());
        }
        calls.add(4, () -> {
            change(doorToDoor, "CLOSING");
            return change(doorToDoor, "DISABLED").andReturn().getResponse().getStatus();
        });

        List<Integer> answers;
        try (ExecutorService executor = Executors.newFixedThreadPool(9)) {
            answers = executor.invokeAll(calls).stream().map(Future::resultNow).toList();
        }

        int disabled = answers.get(4);
        long booked = answers.stream().filter(answer -> answer == 201).count();
        assertThat(answers).allMatch(answer -> List.of(200, 201, 404, 409).contains(answer));
        assertThat(disabled).isEqualTo(booked == 0 ? 200 : 409);
        assertThat(statusOf(doorToDoor)).isEqualTo(booked == 0 ? "DISABLED" : "CLOSING");
    }

    @RepeatedTest(5)
    void aLatePaymentIsNeverLeftInADisabledService() throws Exception {
        String code = codeOf(bookTrip(day).andExpect(status().isCreated()));
        client.startCheckout(code).andExpect(status().isCreated());
        Long bookingId = data.bookingId(companyId, code);
        jdbc.update("UPDATE booking SET status = 'EXPIRED' WHERE id = ?", bookingId);
        change(exclusive, "CLOSING").andExpect(status().isOk());

        List<Callable<Integer>> calls = List.of(
                () -> change(exclusive, "DISABLED").andReturn().getResponse().getStatus(),
                () -> {
                    settle(bookingId);
                    return 200;
                });
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            assertThat(executor.invokeAll(calls).stream().map(Future::resultNow).toList())
                    .allMatch(answer -> List.of(200, 409).contains(answer));
        }

        assertThat(statusOf(exclusive)).isEqualTo("CLOSING");
    }

    // ------------------------------------------------------------------ helpers

    private void disableParcels() throws Exception {
        change(parcel, "CLOSING").andExpect(status().isOk());
        change(parcel, "DISABLED").andExpect(status().isOk());
    }

    /** The provider says the payment of a booking was approved. */
    private void settle(Long bookingId) {
        String externalId = jdbc.queryForObject("SELECT external_id FROM payment WHERE booking_id = ?", String.class,
                bookingId);
        tenantContext.runAs(companyId, () -> ledger.settle(bookingId, externalId, PaymentOutcome.APPROVED));
    }

    private ResultActions change(Offering offering, String status) throws Exception {
        return change(admin, offering, status);
    }

    private ResultActions change(AuthenticatedUser user, Offering offering, String status) throws Exception {
        return patch(user, OFFERINGS + "/" + offering.getId(), "{\"status\":\"" + status + "\"}");
    }

    private ResultActions read(AuthenticatedUser user, String url) throws Exception {
        return mvc.perform(get(url).with(as(user)));
    }

    private ResultActions send(AuthenticatedUser user, String url, String json) throws Exception {
        return mvc.perform(post(url).with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions patch(AuthenticatedUser user, String url, String json) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.patch(url)
                .with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions bookTrip(LocalDate date) throws Exception {
        return client.send("/exclusive-trips", tripBody(date));
    }

    private static String tripBody(LocalDate date) {
        return """
                {"date":"%s","requestedTime":"08:00","passengers":2,
                 "originAddress":"Rojas","destinationAddress":"Aeroparque",%s}
                """.formatted(date, customer(newPhone()));
    }

    private String seatBody() {
        return """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), customer(newPhone()));
    }

    private static String parcelBody(Long slotId) {
        return """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Rojas","destinationAddress":"CABA",
                 "description":"Caja con repuestos","size":"SMALL","cashEnvelope":false,"declaredAmount":null,
                 "senderName":"Ana","senderPhone":"2475 40-8616",
                 "recipientName":"Luis","recipientPhone":"11 5555-0000",%s}
                """.formatted(slotId, customer(newPhone()));
    }

    private String statusOf(Offering offering) {
        return jdbc.queryForObject("SELECT status FROM offering WHERE id = ?", String.class, offering.getId());
    }

    private int slotsOf(Offering offering) {
        return jdbc.queryForObject("SELECT count(*) FROM slot WHERE offering_id = ?", Integer.class,
                offering.getId());
    }
}
