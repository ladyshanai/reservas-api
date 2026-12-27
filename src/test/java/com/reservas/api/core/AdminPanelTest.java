package com.reservas.api.core;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Carlos's panel: weekly rules, blocked days, slot cancellation and the day agenda. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class AdminPanelTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    AdminPanelTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Offering parcel;
    private AuthenticatedUser admin;
    private PublicClient client;
    private String phone;
    /** A day of next week, and its weekday as ISO number (1 = Monday). */
    private LocalDate day;
    private int weekday;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = PublicClient.newPhone();
        day = LocalDate.now(clock).plusDays(7);
        weekday = day.getDayOfWeek().getValue();
    }

    // ------------------------------------------------------------------ weekly rules

    @Test
    void aNewRuleCreatesItsSlotsRightAway() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);

        mvc.perform(get("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()).with(as(admin)))
                .andExpect(jsonPath("$[0].id").value(ruleId))
                .andExpect(jsonPath("$[0].dayOfWeek").value(weekday));
        Long slotId = slotOn(day);
        mvc.perform(get("/api/v1/admin/agenda").param("date", day.toString()).with(as(admin)))
                .andExpect(jsonPath("$.slots[0].slot.id").value(slotId));
        send(post("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()), admin,
                "{\"dayOfWeek\":%d,\"departureTime\":\"03:00\",\"routeId\":%d,\"capacity\":4}"
                        .formatted(weekday, route()))
                .andExpect(status().isConflict());
    }

    @Test
    void capacityCannotGoBelowTheSeatsAlreadySold() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);
        book(slotOn(day), 3);

        updateRule(ruleId, "03:00", 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.slots[0].bookedSeats").value(3));
        updateRule(ruleId, "03:00", 6)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedule.capacity").value(6))
                .andExpect(jsonPath("$.affectedBookings.length()").value(0));
        mvc.perform(get("/api/v1/admin/agenda").param("date", day.toString()).with(as(admin)))
                .andExpect(jsonPath("$.slots[0].slot.capacity").value(6))
                .andExpect(jsonPath("$.slots[0].slot.bookedSeats").value(3));
    }

    @Test
    void changingTheTimeMovesTheSlotsAndListsWhoToCall() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);
        book(slotOn(day), 2);

        updateRule(ruleId, "05:30", 4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affectedBookings.length()").value(1))
                .andExpect(jsonPath("$.affectedBookings[0].departureTime").value("05:30:00"))
                .andExpect(jsonPath("$.affectedBookings[0].customerPhone").value(phone))
                .andExpect(jsonPath("$.affectedBookings[0].bookingCode").exists());
        mvc.perform(get("/api/v1/admin/agenda").param("date", day.toString()).with(as(admin)))
                .andExpect(jsonPath("$.slots[0].slot.departureTime").value("05:30:00"));
    }

    @Test
    void showsWhoAScheduleChangeTouchesBeforeMakingIt() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);
        Long otherRule = createRule(weekday, "16:00", 4);
        scheduleBookings(ruleId, admin).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        requestParcel(slotOn(day.plusDays(7)));
        book(slotOn(day), 2);

        scheduleBookings(ruleId, admin)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value(day.toString()))
                .andExpect(jsonPath("$[0].seats").value(2))
                .andExpect(jsonPath("$[0].departureTime").value("03:00:00"))
                .andExpect(jsonPath("$[0].customerPhone").value(phone))
                .andExpect(jsonPath("$[1].date").value(day.plusDays(7).toString()));
        scheduleBookings(otherRule, admin).andExpect(jsonPath("$.length()").value(0));
        // Looking changes nothing.
        agendaSlots(day).andExpect(jsonPath("$.slots[0].slot.departureTime").value("03:00:00"));
        updateRule(ruleId, "05:30", 4).andExpect(jsonPath("$.affectedBookings.length()").value(2));

        jdbc.update("UPDATE booking SET status = 'CANCELLED' WHERE company_id = ? AND booking_date = ?", companyId, day);
        scheduleBookings(ruleId, admin).andExpect(jsonPath("$.length()").value(1));
        scheduleBookings(ruleId, data.admin(data.newCompany())).andExpect(status().isNotFound());
    }

    @Test
    void deactivatingKeepsBookedSlotsAndReactivatingRestoresTheRest() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);
        Long bookedSlot = slotOn(day);
        book(bookedSlot, 1);
        LocalDate weekAfter = day.plusDays(7);
        slotOn(weekAfter);

        setRuleActive(ruleId, false)
                .andExpect(jsonPath("$.schedule.active").value(false))
                .andExpect(jsonPath("$.affectedBookings.length()").value(1));
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(1));
        agendaSlots(weekAfter).andExpect(jsonPath("$.slots.length()").value(0));

        setRuleActive(ruleId, true).andExpect(status().isOk());
        agendaSlots(weekAfter).andExpect(jsonPath("$.slots.length()").value(1));
    }

    @Test
    void anOnRequestRuleCannotGetAFixedTime() throws Exception {
        Long ruleId = idOf(createRuleFor(data.exclusiveOffering(companyId), 1, null).andExpect(status().isCreated()));

        updateRule(ruleId, "10:00", 4)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La hora se acuerda en cada viaje: este servicio no lleva hora de salida."));
    }

    @Test
    void theTimeOfARuleIsStoredAndShownAsTyped() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);

        assertThat(jdbc.queryForObject("SELECT departure_time::text FROM offering_schedule WHERE id = ?",
                String.class, ruleId)).isEqualTo("03:00:00");
        agendaSlots(day).andExpect(jsonPath("$.slots[0].slot.departureTime").value("03:00:00"));
    }

    @Test
    void eachOfferingOnlyTakesItsKindOfRule() throws Exception {
        Offering exclusive = data.exclusiveOffering(companyId);

        createRuleFor(doorToDoor, weekday, null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Indicá la hora de salida."));
        createRuleFor(exclusive, weekday, "10:00").andExpect(status().isUnprocessableContent());
        createRuleFor(parcel, weekday, "11:00").andExpect(status().isUnprocessableContent());

        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(0));
    }

    @Test
    void aRuleOfTheWrongKindSavedBeforeNeitherProducesSlotsNorSellsSeats() throws Exception {
        Offering exclusive = data.exclusiveOffering(companyId);
        jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, capacity)"
                + " VALUES (?, ?, ?, '10:00', 4)", companyId, exclusive.getId(), weekday);
        createRule(weekday, "03:00", 4);
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(1));

        Long oldSlot = data.slot(companyId, exclusive, day, 4).getId();
        tryToBook(oldSlot, 1).andExpect(status().isUnprocessableContent());
    }

    @Test
    void aDeactivatedRuleStopsSellingItsBookedSlotButKeepsItsCustomers() throws Exception {
        Long ruleId = createRule(weekday, "03:00", 4);
        Long slotId = slotOn(day);
        String code = codeOf(book(slotId, 1));
        String owner = phone;

        setRuleActive(ruleId, false).andExpect(status().isOk());

        publicSlots(day).andExpect(jsonPath("$.length()").value(0));
        phone = PublicClient.newPhone();
        tryToBook(slotId, 1)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida ya no recibe reservas."));
        client.open(code).andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"));

        // Without customers left it also leaves the agenda, and activating the rule sells it again.
        client.changeStatus(code, "CANCELLED").andExpect(status().isOk());
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(0));
        setRuleActive(ruleId, true).andExpect(status().isOk());
        publicSlots(day).andExpect(jsonPath("$[0].id").value(slotId));
        book(slotId, 1);
    }

    // ------------------------------------------------------------------ blocked days

    @Test
    void unblockingReopensTheSlotsThatHadBookings() throws Exception {
        createRule(weekday, "03:00", 4);
        Long slotId = slotOn(day);
        String code = codeOf(book(slotId, 1));
        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk());
        Long general = idOf(block(day, null).andExpect(status().isCreated()));
        Long onlyDoorToDoor = idOf(block(day, doorToDoor.getId()).andExpect(status().isCreated()));

        unblock(general);
        publicSlots(day).andExpect(jsonPath("$.length()").value(0));

        unblock(onlyDoorToDoor);
        publicSlots(day)
                .andExpect(jsonPath("$[0].id").value(slotId))
                .andExpect(jsonPath("$[0].freeSeats").value(4));
        client.open(code).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
    }

    @Test
    void unblockingOneServiceLeavesTheCancelledSlotsOfTheOthers() throws Exception {
        Offering exclusive = data.exclusiveOffering(companyId);
        createRule(weekday, "03:00", 4);
        Long slotId = slotOn(day);
        book(slotId, 1);
        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk());

        unblock(idOf(block(day, exclusive.getId()).andExpect(status().isCreated())));

        publicSlots(day).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aBlockIsRejectedWhileThereAreBookingsAndAcceptedAfterCancellingTheSlot() throws Exception {
        createRule(weekday, "03:00", 4);
        Long slotId = slotOn(day);
        book(slotId, 1);

        block(day, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.bookings[0].customerPhone").value(phone));

        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk());
        block(day, null).andExpect(status().isCreated());
    }

    @Test
    void theBookingsInTheWayOfABlockCanBeSeenBeforeTryingIt() throws Exception {
        createRule(weekday, "03:00", 4);
        book(slotOn(day), 1);
        Offering exclusive = data.exclusiveOffering(companyId);

        affectedBookings(day, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customerPhone").value(phone));
        affectedBookings(day, doorToDoor.getId()).andExpect(jsonPath("$.length()").value(1));
        affectedBookings(day, exclusive.getId()).andExpect(jsonPath("$.length()").value(0));
        affectedBookings(day.plusDays(1), null).andExpect(jsonPath("$.length()").value(0));
        affectedBookings(LocalDate.now(clock).minusDays(1), null).andExpect(status().isUnprocessableContent());

        // Looking changes nothing.
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(1));
        mvc.perform(get("/api/v1/admin/blocked-periods").with(as(admin)))
                .andExpect(jsonPath("$.length()").value(0));

        AuthenticatedUser otherAdmin = data.admin(data.newCompany());
        mvc.perform(get("/api/v1/admin/blocked-periods/affected-bookings").param("startDate", day.toString())
                        .param("endDate", day.toString()).with(as(otherAdmin)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void blockingDeletesEmptySlotsAndUnblockingBringsThemBack() throws Exception {
        createRule(weekday, "03:00", 4);
        slotOn(day);

        Long blockId = idOf(block(day, doorToDoor.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offeringName").value("Puerta a puerta")));
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(0));
        mvc.perform(get("/api/v1/admin/blocked-periods").with(as(admin)))
                .andExpect(jsonPath("$[0].id").value(blockId));

        mvc.perform(delete("/api/v1/admin/blocked-periods/{id}", blockId).with(as(admin)).with(csrf()))
                .andExpect(status().isNoContent());
        agendaSlots(day).andExpect(jsonPath("$.slots.length()").value(1));
    }

    @Test
    void pastDaysCannotBeBlocked() throws Exception {
        block(LocalDate.now(clock).minusDays(1), null).andExpect(status().isUnprocessableContent());
    }

    // ------------------------------------------------------------------ slot cancellation

    @Test
    void cancellingASlotCancelsItsBookingsAndListsTheCustomers() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        String bookingCode = codeOf(book(slotId, 2));
        String parcelCode = codeOf(requestParcel(slotId));

        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slot.status").value("CANCELLED"))
                .andExpect(jsonPath("$.affectedBookings.length()").value(2));

        client.open(bookingCode).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        client.open(parcelCode).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        client.read("/offerings/{id}/slots", doorToDoor.getId())
                .andExpect(jsonPath("$[?(@.id == %d)]".formatted(slotId)).isEmpty());
        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void aSlotWithAParcelOnItsWayCannotBeCancelled() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        ResultActions parcel = requestParcel(slotId);
        Long parcelId = data.parcelId(companyId, codeOf(parcel));
        send(put("/api/v1/admin/parcels/{id}/quote", parcelId), admin, "{\"price\":5000}");
        client.changeStatus(codeOf(parcel), "CONFIRMED").andExpect(status().isOk());
        send(patch("/api/v1/admin/parcels/{id}", parcelId), admin, "{\"status\":\"PICKED_UP\"}");

        send(patch("/api/v1/admin/slots/{id}", slotId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida tiene paquetes ya retirados: no se puede cancelar."));
    }

    // ------------------------------------------------------------------ agenda and access

    @Test
    void theAgendaShowsPassengersParcelsAndTheExclusiveTrip() throws Exception {
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        data.exclusiveOffering(companyId);
        Long slotId = data.slot(companyId, doorToDoor, tuesday, 4).getId();
        book(slotId, 2);
        requestParcel(slotId);
        Long tripId = data.exclusiveTripId(companyId, codeOf(requestTrip(tuesday)));

        mvc.perform(get("/api/v1/admin/agenda").param("date", tuesday.toString()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[0].offeringName").value("Puerta a puerta"))
                .andExpect(jsonPath("$.slots[0].passengers[0].seats").value(2))
                .andExpect(jsonPath("$.slots[0].passengers[0].originAddress").value("Av. Siempreviva 742, Rojas"))
                .andExpect(jsonPath("$.slots[0].passengers[0].customer.phone").value(phone))
                .andExpect(jsonPath("$.slots[0].passengers[0].bookingCode").exists())
                .andExpect(jsonPath("$.slots[0].parcels[0].parcel.description").value("Caja"))
                .andExpect(jsonPath("$.exclusiveTrips[0].trip.id").value(tripId));

        AuthenticatedUser otherAdmin = data.admin(data.newCompany());
        mvc.perform(get("/api/v1/admin/agenda").param("date", tuesday.toString()).with(as(otherAdmin)))
                .andExpect(jsonPath("$.slots.length()").value(0))
                .andExpect(jsonPath("$.exclusiveTrips.length()").value(0));
    }

    @Test
    void theCompanyCanCancelAConfirmedExclusiveTripAndTheDayIsFreed() throws Exception {
        LocalDate tuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        data.exclusiveOffering(companyId);
        ResultActions trip = requestTrip(tuesday);
        Long tripId = data.exclusiveTripId(companyId, codeOf(trip));

        send(patch("/api/v1/admin/exclusive-trips/{id}", tripId), admin, "{\"status\":\"CANCELLED\"}")
                .andExpect(jsonPath("$.trip.status").value("CANCELLED"));
        client.read("/exclusive-trips/available-days")
                .andExpect(jsonPath("$[?(@.date == '%s')]".formatted(tuesday)).isNotEmpty());
    }

    @Test
    void thePanelNeedsTheAdminSession() throws Exception {
        mvc.perform(get("/api/v1/admin/agenda").param("date", day.toString())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/blocked-periods")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/blocked-periods/affected-bookings").param("startDate", day.toString())
                .param("endDate", day.toString())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/schedules/{id}/affected-bookings", 1L)).andExpect(status().isUnauthorized());
        for (MockHttpServletRequestBuilder write : new MockHttpServletRequestBuilder[] {
                post("/api/v1/admin/blocked-periods"),
                patch("/api/v1/admin/slots/{id}", 1L),
                post("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()),
                put("/api/v1/admin/schedules/{id}", 1L)}) {
            mvc.perform(write.with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ------------------------------------------------------------------ helpers

    private Long createRule(int dayOfWeek, String time, int capacity) throws Exception {
        return idOf(send(post("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()), admin,
                "{\"dayOfWeek\":%d,\"departureTime\":\"%s\",\"routeId\":%d,\"capacity\":%d}"
                        .formatted(dayOfWeek, time, route(), capacity))
                .andExpect(status().isCreated()));
    }

    private Long route() {
        return data.route(companyId, "Rojas a Capital");
    }

    /** Without time when it is null. */
    private ResultActions createRuleFor(Offering offering, int dayOfWeek, String time) throws Exception {
        return send(post("/api/v1/admin/offerings/{id}/schedules", offering.getId()), admin,
                "{\"dayOfWeek\":%d,\"departureTime\":%s,\"capacity\":4}"
                        .formatted(dayOfWeek, time == null ? null : "\"" + time + "\""));
    }

    private ResultActions updateRule(Long ruleId, String time, int capacity) throws Exception {
        return send(put("/api/v1/admin/schedules/{id}", ruleId), admin,
                "{\"departureTime\":\"%s\",\"routeId\":%d,\"capacity\":%d}".formatted(time, route(), capacity));
    }

    private ResultActions scheduleBookings(Long ruleId, AuthenticatedUser user) throws Exception {
        return mvc.perform(get("/api/v1/admin/schedules/{id}/affected-bookings", ruleId).with(as(user)));
    }

    private ResultActions setRuleActive(Long ruleId, boolean active) throws Exception {
        return send(patch("/api/v1/admin/schedules/{id}", ruleId), admin, "{\"active\":" + active + "}");
    }

    private Long slotOn(LocalDate date) throws Exception {
        String json = agendaSlots(date).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.slots[0].slot.id")).longValue();
    }

    private ResultActions agendaSlots(LocalDate date) throws Exception {
        return mvc.perform(get("/api/v1/admin/agenda").param("date", date.toString()).with(as(admin)))
                .andExpect(status().isOk());
    }

    private ResultActions publicSlots(LocalDate date) throws Exception {
        return client.read("/offerings/{id}/slots?from=%s&to=%s".formatted(date, date), doorToDoor.getId())
                .andExpect(status().isOk());
    }

    private ResultActions book(Long slotId, int seats) throws Exception {
        return tryToBook(slotId, seats).andExpect(status().isCreated());
    }

    private ResultActions tryToBook(Long slotId, int seats) throws Exception {
        return client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA",%s}""".formatted(slotId, seats, customer(phone)));
    }

    private ResultActions requestParcel(Long slotId) throws Exception {
        return client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"A 1","destinationAddress":"B 2",
                 "description":"Caja","size":"SMALL","cashEnvelope":false,"senderName":"Ana",
                 "senderPhone":"2475408616","recipientName":"Luis","recipientPhone":"1155550000",%s}"""
                .formatted(slotId, customer(phone))).andExpect(status().isCreated());
    }

    private ResultActions requestTrip(LocalDate date) throws Exception {
        return client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"14:00","passengers":1,
                 "originAddress":"Ezeiza","destinationAddress":"Rojas",%s}""".formatted(date, customer(phone)))
                .andExpect(status().isCreated());
    }

    private ResultActions affectedBookings(LocalDate date, Long offeringId) throws Exception {
        var request = get("/api/v1/admin/blocked-periods/affected-bookings").param("startDate", date.toString())
                .param("endDate", date.toString()).with(as(admin));
        if (offeringId != null) {
            request.param("offeringId", offeringId.toString());
        }
        return mvc.perform(request);
    }

    private ResultActions block(LocalDate date, Long offeringId) throws Exception {
        return send(post("/api/v1/admin/blocked-periods"), admin,
                "{\"startDate\":\"%s\",\"endDate\":\"%s\",\"reason\":\"Feriado\",\"offeringId\":%s}"
                        .formatted(date, date, offeringId));
    }

    private void unblock(Long blockId) throws Exception {
        mvc.perform(delete("/api/v1/admin/blocked-periods/{id}", blockId).with(as(admin)).with(csrf()))
                .andExpect(status().isNoContent());
    }

    private ResultActions send(MockHttpServletRequestBuilder request, AuthenticatedUser user, String body)
            throws Exception {
        return mvc.perform(request.with(as(user)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
