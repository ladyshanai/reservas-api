package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** The home page of the panel: today's numbers and the work still pending. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class AdminDashboardTest {

    private static final String URL = "/api/v1/admin/dashboard";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    AdminDashboardTest(MockMvc mvc, TestData data, JdbcTemplate jdbc, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Offering parcel;
    private AuthenticatedUser admin;
    private PublicClient client;
    private LocalDate today;
    private LocalDate later;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        today = LocalDate.now(clock);
        later = today.plusDays(7);
        data.rate(companyId, doorToDoor, "15000.00", today);
    }

    @Test
    void sumsUpTheDeparturesAndConfirmedPassengersOfToday() throws Exception {
        data.exclusiveOffering(companyId);
        Long late = data.slot(companyId, doorToDoor, later, LocalTime.of(16, 0), 4).getId();
        Long early = data.slot(companyId, doorToDoor, later, LocalTime.of(3, 0), 4).getId();
        Long cancelled = data.slot(companyId, doorToDoor, later, LocalTime.of(20, 0), 4).getId();
        Long otherDay = data.slot(companyId, doorToDoor, later.plusDays(1), 4).getId();
        pay(book(early, 2));
        book(early, 1);
        pay(book(late, 1));
        pay(book(otherDay, 3));
        pay(bookTrip(3));
        // Customers cannot book a departure that already left, so today is reached by moving the day.
        moveSlot(late, today);
        moveSlot(early, today);
        moveSlot(cancelled, today);
        jdbc.update("UPDATE slot SET status = 'CANCELLED' WHERE id = ?", cancelled);
        moveTrips(today);

        dashboard(admin)
                .andExpect(jsonPath("$.date").value(today.toString()))
                .andExpect(jsonPath("$.today.departureCount").value(3))
                .andExpect(jsonPath("$.today.confirmedPassengers").value(6))
                .andExpect(jsonPath("$.today.departures.length()").value(3))
                .andExpect(jsonPath("$.today.departures[0].slot.departureTime").value("03:00:00"))
                .andExpect(jsonPath("$.today.departures[0].slot.bookedSeats").value(3))
                .andExpect(jsonPath("$.today.departures[0].slot.capacity").value(4))
                .andExpect(jsonPath("$.today.departures[0].offeringName").value("Puerta a puerta"))
                .andExpect(jsonPath("$.today.departures[1].slot.departureTime").value("16:00:00"))
                .andExpect(jsonPath("$.today.departures[2].slot.status").value("CANCELLED"))
                .andExpect(jsonPath("$.today.exclusiveTrips.length()").value(1))
                .andExpect(jsonPath("$.today.exclusiveTrips[0].departureTime").value("08:00:00"))
                .andExpect(jsonPath("$.today.exclusiveTrips[0].passengers").value(3));
    }

    @Test
    void countsPendingPaymentsAndPointsToTheFirstDay() throws Exception {
        data.exclusiveOffering(companyId);
        Long slotId = data.slot(companyId, doorToDoor, later, 4).getId();
        Long nextSlotId = data.slot(companyId, doorToDoor, later.plusDays(1), 4).getId();
        book(nextSlotId, 1);
        book(slotId, 1);
        book(slotId, 1);
        pay(book(slotId, 1));
        bookTrip(1);

        dashboard(admin)
                .andExpect(jsonPath("$.pending.doorToDoorPayments").value(3))
                .andExpect(jsonPath("$.pending.firstDoorToDoorPaymentDate").value(later.toString()))
                .andExpect(jsonPath("$.pending.exclusiveTripPayments").value(1));
    }

    @Test
    void countsParcelsAndTripsThatWaitForTheCompany() throws Exception {
        data.exclusiveOffering(companyId);
        Long slotId = data.slot(companyId, doorToDoor, later, 4).getId();
        requestParcel(slotId);
        setParcelStatus(requestParcel(slotId), "CONFIRMED", later);
        setParcelStatus(requestParcel(slotId), "CONFIRMED", today.minusDays(1));
        setParcelStatus(requestParcel(slotId), "PICKED_UP", today.minusDays(2));
        setParcelStatus(requestParcel(slotId), "PICKED_UP", today);
        pay(bookTrip(1));

        dashboard(admin)
                .andExpect(jsonPath("$.pending.parcelsToQuote").value(1))
                .andExpect(jsonPath("$.pending.lateParcelPickups").value(1))
                .andExpect(jsonPath("$.pending.lateParcelDeliveries").value(1))
                .andExpect(jsonPath("$.pending.unfinishedTrips").value(0));

        moveTrips(today.minusDays(1));
        dashboard(admin).andExpect(jsonPath("$.pending.unfinishedTrips").value(1));

        jdbc.update("UPDATE booking SET status = 'REQUESTED' WHERE id IN"
                + " (SELECT booking_id FROM exclusive_trip WHERE company_id = ?)", companyId);
        dashboard(admin)
                .andExpect(jsonPath("$.pending.unfinishedTrips").value(0))
                .andExpect(jsonPath("$.pending.tripsToReview").value(1));
    }

    @Test
    void namesTheServicesWithoutACurrentPrice() throws Exception {
        data.rate(companyId, parcel, "SMALL", "3000.00", today);
        data.rate(companyId, parcel, "MEDIUM", "6000.00", today);
        data.rate(companyId, parcel, "LARGE", "9000.00", today.plusDays(1));

        dashboard(admin)
                .andExpect(jsonPath("$.pending.offeringsWithoutRate.length()").value(1))
                .andExpect(jsonPath("$.pending.offeringsWithoutRate[0].id").value(parcel.getId()))
                .andExpect(jsonPath("$.pending.offeringsWithoutRate[0].name").value("Paquetería"));

        data.rate(companyId, parcel, "LARGE", "8000.00", today);
        dashboard(admin).andExpect(jsonPath("$.pending.offeringsWithoutRate.length()").value(0));
    }

    @Test
    void isOnlyForTheCompanysAdmin() throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, later, 4).getId();
        book(slotId, 1);
        requestParcel(slotId);

        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        dashboard(data.admin(data.newCompany()))
                .andExpect(jsonPath("$.today.departureCount").value(0))
                .andExpect(jsonPath("$.today.departures.length()").value(0))
                .andExpect(jsonPath("$.pending.doorToDoorPayments").value(0))
                .andExpect(jsonPath("$.pending.firstDoorToDoorPaymentDate").isEmpty())
                .andExpect(jsonPath("$.pending.parcelsToQuote").value(0))
                .andExpect(jsonPath("$.pending.offeringsWithoutRate.length()").value(0));
    }

    // ------------------------------------------------------------------ helpers

    /** What the customer keeps. */
    private record Receipt(String code, String phone) {
    }

    private ResultActions dashboard(AuthenticatedUser user) throws Exception {
        return mvc.perform(get(URL).with(as(user))).andExpect(status().isOk());
    }

    private void pay(Receipt receipt) throws Exception {
        client.pay(receipt.code(), receipt.phone());
    }

    private Receipt book(Long slotId, int seats) throws Exception {
        String phone = newPhone();
        return new Receipt(codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA",%s}""".formatted(slotId, seats, customer(phone)))
                .andExpect(status().isCreated())), phone);
    }

    private Receipt bookTrip(int passengers) throws Exception {
        String phone = newPhone();
        LocalDate tuesday = today.with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        return new Receipt(codeOf(client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","direction":"OUTBOUND","passengers":%d,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(tuesday, passengers, customer(phone))).andExpect(status().isCreated())), phone);
    }

    private String requestParcel(Long slotId) throws Exception {
        return codeOf(client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"A 1","destinationAddress":"B 2",
                 "description":"Caja","size":"SMALL","cashEnvelope":false,"senderName":"Ana",
                 "senderPhone":"2475408616","recipientName":"Luis","recipientPhone":"1155550000",%s}"""
                .formatted(slotId, customer(newPhone()))).andExpect(status().isCreated()));
    }

    private void setParcelStatus(String code, String status, LocalDate date) {
        jdbc.update("UPDATE booking SET status = ?, booking_date = ?, applied_price = 1000 WHERE code = ?",
                status, date, code);
    }

    private void moveSlot(Long slotId, LocalDate date) {
        jdbc.update("UPDATE slot SET slot_date = ? WHERE id = ?", date, slotId);
        jdbc.update("UPDATE booking SET booking_date = ? WHERE slot_id = ?", date, slotId);
    }

    private void moveTrips(LocalDate date) {
        jdbc.update("UPDATE booking SET booking_date = ? WHERE id IN"
                + " (SELECT booking_id FROM exclusive_trip WHERE company_id = ?)", date, companyId);
        jdbc.update("UPDATE exclusive_trip SET confirmed_date = ? WHERE company_id = ?", date, companyId);
    }
}
