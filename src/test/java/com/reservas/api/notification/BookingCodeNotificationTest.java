package com.reservas.api.notification;

import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.notification.domain.OutgoingMessage;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.RecordingMessageSender;
import com.reservas.api.support.TestData;

/** Every new booking sends its code to the customer's phone by the channel they chose, without ever failing the booking. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class, RecordingMessageSender.class})
class BookingCodeNotificationTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final RecordingMessageSender messages;

    BookingCodeNotificationTest(MockMvc mvc, TestData data, Clock clock, RecordingMessageSender messages) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.messages = messages;
    }

    private Long companyId;
    private Slot slot;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        messages.clear();
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock).minusDays(1));
        data.parcelOffering(companyId, doorToDoor);
        data.exclusiveOffering(companyId);
        slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    @Test
    void doorToDoorSendsTheCodeByWhatsAppWhenTheCustomerDoesNotChoose() throws Exception {
        String phone = newPhone();
        String code = codeOf(client.send("/bookings", doorToDoor(phone, null)).andExpect(status().isCreated()));

        OutgoingMessage message = messages.next();
        assertThat(message.channel()).isEqualTo(ContactChannel.WHATSAPP);
        assertThat(message.to().e164()).isEqualTo("+549" + phone);
        assertThat(message.text())
                .startsWith(companyName() + ": tu código de reserva es " + spaced(code) + " (Puerta a puerta, ")
                .contains("Pagala antes de las ")
                .endsWith("/mi-reserva con este código.");
    }

    @Test
    void parcelSendsTheCodeBySmsWhenChosen() throws Exception {
        String phone = newPhone();
        String code = codeOf(client.send("/parcels", parcel(phone, "SMS")).andExpect(status().isCreated()));

        OutgoingMessage message = messages.next();
        assertThat(message.channel()).isEqualTo(ContactChannel.SMS);
        assertThat(message.to().e164()).isEqualTo("+549" + phone);
        assertThat(message.text()).contains(spaced(code), "(Paquetería, ").doesNotContain("Pagala");
    }

    @Test
    void exclusiveTripSendsTheCodeByTheChosenChannel() throws Exception {
        String phone = newPhone();
        String code = codeOf(client.send("/exclusive-trips", exclusiveTrip(phone, "WHATSAPP"))
                .andExpect(status().isCreated()));

        OutgoingMessage message = messages.next();
        assertThat(message.channel()).isEqualTo(ContactChannel.WHATSAPP);
        assertThat(message.text()).contains(spaced(code), "(Viaje exclusivo, ", "Pagala antes de las ");
    }

    @Test
    void aFailedDeliveryNeverBreaksTheBooking() throws Exception {
        messages.failNextSend();
        String phone = newPhone();

        String code = codeOf(client.send("/bookings", doorToDoor(phone, "SMS")).andExpect(status().isCreated()));

        client.open(code).andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"));
        Thread.sleep(300);
        assertThat(messages.pending()).isEmpty();
    }

    @Test
    void aRejectedBookingSendsNothing() throws Exception {
        client.send("/bookings", doorToDoor(newPhone(), null).replace("\"seats\":1", "\"seats\":9"))
                .andExpect(status().is4xxClientError());

        Thread.sleep(300);
        assertThat(messages.pending()).isEmpty();
    }

    @Test
    void anUnknownChannelIsRejected() throws Exception {
        client.send("/bookings", doorToDoor(newPhone(), "TELEGRAM")).andExpect(status().isBadRequest());
    }

    @Test
    void theWebOffersTheChannelsOfTheProvider() throws Exception {
        client.read("").andExpect(status().isOk())
                .andExpect(jsonPath("$.messageChannels[0]").value("WHATSAPP"))
                .andExpect(jsonPath("$.messageChannels[1]").value("SMS"));
    }

    // ------------------------------------------------------------------ helpers

    private String companyName() {
        return "Test company " + data.slugOf(companyId).substring("test-".length());
    }

    private static String spaced(String code) {
        return code.substring(0, 4) + " " + code.substring(4);
    }

    private static String customer(String phone, String channel) {
        String notifyBy = channel == null ? "" : ",\"notifyBy\":\"" + channel + "\"";
        return """
                "customer":{"name":"%s","phone":"%s"%s}""".formatted(PublicClient.NAME, phone, notifyBy);
    }

    private String doorToDoor(String phone, String channel) {
        return """
                {"slotId":%d,"seats":1,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Av. Corrientes 1234, CABA",%s}
                """.formatted(slot.getId(), customer(phone, channel));
    }

    private String parcel(String phone, String channel) {
        return """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA","description":"Caja con repuestos",
                 "size":"SMALL","cashEnvelope":false,"declaredAmount":null,
                 "senderName":"Ana","senderPhone":"2475 40-8616",
                 "recipientName":"Luis","recipientPhone":"11 5555-0000",%s}
                """.formatted(slot.getId(), customer(phone, channel));
    }

    private String exclusiveTrip(String phone, String channel) {
        LocalDate nextTuesday = LocalDate.now(clock).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        return """
                {"date":"%s","requestedTime":"08:00","passengers":2,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",
                 "flightCode":"ar1234",%s}
                """.formatted(nextTuesday, customer(phone, channel));
    }
}
