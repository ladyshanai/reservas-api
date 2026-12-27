package com.reservas.api.transfers.shared;

import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** "Mis reservas": what each card shows, and only to the browser that may manage the booking. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class MyBookingsTest {

    private static final String ORIGIN = "Calle Privada 123";
    private static final String DESTINATION = "Avenida Reservada 456";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    MyBookingsTest(MockMvc mvc, TestData data, JdbcTemplate jdbc, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private Long companyId;
    private LocalDate today;
    private Slot slot;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        data.exclusiveOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", today);
        slot = data.slot(companyId, doorToDoor, today.plusDays(7), 20);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    @Test
    void aTripShowsItsDepartureItsPriceAndHowItsPaymentStands() throws Exception {
        String code = bookTrip();

        client.read("/bookings").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value(code))
                .andExpect(jsonPath("$[0].offeringName").value("Puerta a puerta"))
                .andExpect(jsonPath("$[0].date").value(slot.getDate().toString()))
                .andExpect(jsonPath("$[0].time").value(slot.getDepartureTime() + ":00"))
                .andExpect(jsonPath("$[0].route").value(slot.getRouteName()))
                .andExpect(jsonPath("$[0].price").value(15000.00))
                .andExpect(jsonPath("$[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$[0].paymentDueAt").isNotEmpty())
                .andExpect(jsonPath("$[0].upcoming").value(true));

        client.pay(code);
        client.read("/bookings").andExpect(jsonPath("$[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$[0].paymentStatus").value("APPROVED"))
                .andExpect(jsonPath("$[0].paymentDueAt").isEmpty());
    }

    @Test
    void aParcelHasNoPriceUntilTheCompanySetsIt() throws Exception {
        String code = askForParcel();

        client.read("/bookings").andExpect(jsonPath("$[0].status").value("REQUESTED"))
                .andExpect(jsonPath("$[0].time").value(slot.getDepartureTime() + ":00"))
                .andExpect(jsonPath("$[0].price").isEmpty())
                .andExpect(jsonPath("$[0].paymentStatus").isEmpty());

        update(code, "status = 'QUOTED', applied_price = 7500");
        client.read("/bookings").andExpect(jsonPath("$[0].price").value(7500));
    }

    @Test
    void anExclusiveTripLeavesAtItsOwnTime() throws Exception {
        bookExclusive(today.with(TemporalAdjusters.next(DayOfWeek.TUESDAY)));

        client.read("/bookings").andExpect(jsonPath("$[0].offeringName").value("Viaje exclusivo"))
                .andExpect(jsonPath("$[0].time").value("08:30:00"));
    }

    @Test
    void theCardsCarryNoPersonalData() throws Exception {
        String phone = newPhone();
        client.send("/bookings", trip(phone)).andExpect(status().isCreated());
        askForParcel();

        String body = client.read("/bookings").andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(PublicClient.NAME, phone, ORIGIN, DESTINATION, "Juan Destinatario", "\"id\"");
        Map<String, Object> card = JsonPath.read(body, "$[0]");
        assertThat(card).containsOnlyKeys("code", "offeringName", "date", "time", "route", "status", "price",
                "paymentDueAt", "paymentStatus", "upcoming");
    }

    @Test
    void whatEndedOrAlreadyPassedIsNoLongerUpcoming() throws Exception {
        String code = bookTrip();
        client.pay(code);

        isUpcoming(true, "booking_date = '%s'".formatted(today), code);
        isUpcoming(false, "booking_date = '%s'".formatted(today.minusDays(1)), code);
        // It is still travelling.
        isUpcoming(true, "status = 'PICKED_UP'", code);
        for (String ended : List.of("CANCELLED", "EXPIRED", "REJECTED", "COMPLETED")) {
            isUpcoming(false, "booking_date = '%s', status = '%s'".formatted(today.plusDays(1), ended), code);
        }
    }

    @Test
    void anotherBrowserAndAnotherCompanySeeNothing() throws Exception {
        bookTrip();

        PublicClient.of(mvc, data.slugOf(companyId)).read("/bookings").andExpect(jsonPath("$", empty()));
        PublicClient.of(mvc, data.slugOf(data.newCompany())).holding(client.browserKey()).read("/bookings")
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void theLatestTripsComeFirst() throws Exception {
        String later = bookTrip();
        String sooner = bookTrip();
        update(sooner, "booking_date = '%s'".formatted(today.plusDays(2)));

        client.read("/bookings").andExpect(jsonPath("$[*].code", contains(later, sooner)));
    }

    private void isUpcoming(boolean expected, String change, String code) throws Exception {
        update(code, change);
        client.read("/bookings").andExpect(jsonPath("$[0].upcoming").value(expected));
    }

    private void update(String code, String change) {
        jdbc.update("UPDATE booking SET " + change + " WHERE id = ?", data.bookingId(companyId, code));
    }

    private String bookTrip() throws Exception {
        return codeOf(client.send("/bookings", trip(newPhone())).andExpect(status().isCreated()));
    }

    private String trip(String phone) {
        return """
                {"slotId":%d,"seats":1,"originAddress":"%s","destinationAddress":"%s",%s}
                """.formatted(slot.getId(), ORIGIN, DESTINATION, customer(phone));
    }

    private String askForParcel() throws Exception {
        return codeOf(client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","size":"SMALL","description":"Sobre",
                 "originAddress":"%s","destinationAddress":"%s","cashEnvelope":false,
                 "senderName":"Ana","senderPhone":"2475111111",
                 "recipientName":"Juan Destinatario","recipientPhone":"1144445555",%s}
                """.formatted(slot.getId(), ORIGIN, DESTINATION, customer(newPhone()))).andExpect(status().isCreated()));
    }

    private void bookExclusive(LocalDate date) throws Exception {
        client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:30","passengers":2,"originAddress":"%s","destinationAddress":"%s",%s}
                """.formatted(date, ORIGIN, DESTINATION, customer(newPhone()))).andExpect(status().isCreated());
    }
}
