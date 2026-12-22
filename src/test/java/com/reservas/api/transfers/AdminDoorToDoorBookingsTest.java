package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** The "Puerta a puerta" view of the panel: door-to-door bookings of one day, filtered by status. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class AdminDoorToDoorBookingsTest {

    private static final String URL = "/api/v1/admin/door-to-door-bookings";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    AdminDoorToDoorBookingsTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Offering doorToDoor;
    private AuthenticatedUser admin;
    private PublicClient client;
    private LocalDate day;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock));
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        day = LocalDate.now(clock).plusDays(7);
    }

    @Test
    void listsTheDayBookingsByDepartureTimeWithoutParcelsNorOtherDays() throws Exception {
        Long late = data.slot(companyId, doorToDoor, day, LocalTime.of(18, 30), 4).getId();
        Long early = data.slot(companyId, doorToDoor, day, LocalTime.of(3, 0), 4).getId();
        Long nextDay = data.slot(companyId, doorToDoor, day.plusDays(1), 4).getId();
        String phone = PublicClient.newPhone();
        book(late, 1, PublicClient.newPhone());
        book(early, 2, phone);
        book(nextDay, 1, PublicClient.newPhone());
        requestParcel(early, PublicClient.newPhone());

        dayBookings(day, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].departureTime").value("03:00:00"))
                .andExpect(jsonPath("$[0].seats").value(2))
                .andExpect(jsonPath("$[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$[0].route").value("Rojas a Capital"))
                .andExpect(jsonPath("$[0].offeringName").value("Puerta a puerta"))
                .andExpect(jsonPath("$[0].customer.phone").value(phone))
                .andExpect(jsonPath("$[0].originAddress").value("Av. Siempreviva 742, Rojas"))
                .andExpect(jsonPath("$[0].destinationAddress").value("Florida 100, CABA"))
                .andExpect(jsonPath("$[0].bookingCode").exists())
                .andExpect(jsonPath("$[1].departureTime").value("18:30:00"));
    }

    @Test
    void filtersByStatusIncludingCancelledOnes() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        String paidPhone = PublicClient.newPhone();
        String paid = codeOf(book(slotId, 1, paidPhone));
        String cancelledPhone = PublicClient.newPhone();
        String cancelled = codeOf(book(slotId, 1, cancelledPhone));
        String pending = codeOf(book(slotId, 1, PublicClient.newPhone()));
        client.pay(paid, paidPhone);
        client.changeStatus(cancelled, cancelledPhone, "CANCELLED").andExpect(status().isOk());

        dayBookings(day, "CONFIRMED")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingCode").value(paid));
        dayBookings(day, "CANCELLED")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingCode").value(cancelled));
        dayBookings(day, "PENDING_PAYMENT")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingCode").value(pending));
        dayBookings(day, "EXPIRED").andExpect(jsonPath("$.length()").value(0));
        dayBookings(day, null).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void marksTheDaysThatHaveBookingsWithoutCancelledOnesNorParcels() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        book(slotId, 1, PublicClient.newPhone());
        book(slotId, 2, PublicClient.newPhone());
        String phone = PublicClient.newPhone();
        String cancelled = codeOf(book(data.slot(companyId, doorToDoor, day.plusDays(1), 4).getId(), 1, phone));
        client.changeStatus(cancelled, phone, "CANCELLED").andExpect(status().isOk());
        requestParcel(data.slot(companyId, doorToDoor, day.plusDays(2), 4).getId(), PublicClient.newPhone());

        bookedDays(day, day.plusDays(6), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].date").value(day.toString()))
                .andExpect(jsonPath("$[0].bookings").value(2));
        bookedDays(day, day.plusDays(6), data.admin(data.newCompany()))
                .andExpect(jsonPath("$.length()").value(0));
        bookedDays(day, day.plusDays(365), admin).andExpect(status().isUnprocessableContent());
        mvc.perform(get(URL + "/days").param("from", day.toString()).param("to", day.toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anotherCompanySeesNothing() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        book(slotId, 1, PublicClient.newPhone());

        AuthenticatedUser otherAdmin = data.admin(data.newCompany());
        mvc.perform(get(URL).param("date", day.toString()).with(as(otherAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void needsTheAdminSessionAndValidParameters() throws Exception {
        mvc.perform(get(URL).param("date", day.toString())).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).with(as(admin))).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("date", "18/12/2026").with(as(admin))).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("date", day.toString()).param("status", "PAID").with(as(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions bookedDays(LocalDate from, LocalDate to, AuthenticatedUser user) throws Exception {
        return mvc.perform(get(URL + "/days").param("from", from.toString()).param("to", to.toString())
                .with(as(user)));
    }

    private ResultActions dayBookings(LocalDate date, String status) throws Exception {
        var request = get(URL).param("date", date.toString()).with(as(admin));
        if (status != null) {
            request.param("status", status);
        }
        return mvc.perform(request).andExpect(status().isOk());
    }

    private ResultActions book(Long slotId, int seats, String phone) throws Exception {
        return client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA",%s}""".formatted(slotId, seats, customer(phone)))
                .andExpect(status().isCreated());
    }

    private void requestParcel(Long slotId, String phone) throws Exception {
        client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"A 1","destinationAddress":"B 2",
                 "description":"Caja","size":"SMALL","cashEnvelope":false,"senderName":"Ana",
                 "senderPhone":"2475408616","recipientName":"Luis","recipientPhone":"1155550000",%s}"""
                .formatted(slotId, customer(phone))).andExpect(status().isCreated());
    }
}
