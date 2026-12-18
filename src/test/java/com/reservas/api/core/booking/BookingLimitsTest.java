package com.reservas.api.core.booking;

import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Abuse limits of the public layer: 4 bookings per day per phone and per IP, and no guessing of codes. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class BookingLimitsTest {

    private static final String LIMIT_REACHED = "Llegaste al límite de 4 reservas por día. Probá de nuevo mañana.";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    BookingLimitsTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Slot slot;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        companyId = data.newCompany();
        Offering offering = data.fixedPriceOffering(companyId);
        data.rate(companyId, offering, "15000.00", today);
        slot = data.slot(companyId, offering, today.plusDays(7), 20);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    @Test
    void aPhoneCanMakeFourBookingsADayEvenIfItCancelsThem() throws Exception {
        String phone = newPhone();
        for (int i = 0; i < 4; i++) {
            String code = codeOf(book(client, phone).andExpect(status().isCreated()));
            client.changeStatus(code, phone, "CANCELLED").andExpect(status().isOk());
        }

        book(client, phone)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value(LIMIT_REACHED));
        book(client, newPhone()).andExpect(status().isCreated());
    }

    @Test
    void anIpCanMakeFourBookingsADayWhateverThePhone() throws Exception {
        PublicClient sameIp = client.fromIp("192.0.2.10");
        for (int i = 0; i < 4; i++) {
            book(sameIp, newPhone()).andExpect(status().isCreated());
        }

        book(sameIp, newPhone())
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value(LIMIT_REACHED));
        book(client.fromIp("192.0.2.11"), newPhone()).andExpect(status().isCreated());
    }

    @Test
    void failedBookingsDoNotCountAgainstTheIp() throws Exception {
        PublicClient sameIp = client.fromIp("192.0.2.20");
        Slot full = data.slot(companyId, slot.getOffering(), slot.getDate().plusDays(1), 1);
        for (int i = 0; i < 5; i++) {
            sameIp.send("/bookings", body(full.getId(), 2, newPhone())).andExpect(status().isUnprocessableContent());
        }

        book(sameIp, newPhone()).andExpect(status().isCreated());
    }

    @Test
    void theLimitIsPerCompany() throws Exception {
        PublicClient sameIp = client.fromIp("192.0.2.30");
        for (int i = 0; i < 4; i++) {
            book(sameIp, newPhone()).andExpect(status().isCreated());
        }

        Long otherId = data.newCompany();
        Offering otherOffering = data.fixedPriceOffering(otherId);
        data.rate(otherId, otherOffering, "15000.00", LocalDate.now(clock));
        Slot otherSlot = data.slot(otherId, otherOffering, LocalDate.now(clock).plusDays(7), 4);
        PublicClient.of(mvc, data.slugOf(otherId)).fromIp("192.0.2.30")
                .send("/bookings", body(otherSlot.getId(), 1, newPhone()))
                .andExpect(status().isCreated());
    }

    @Test
    void tenFailedLookupsBlockTheIpEvenForARealBooking() throws Exception {
        String phone = newPhone();
        String code = codeOf(book(client, phone));
        PublicClient guesser = client.fromIp("192.0.2.40");

        for (int i = 0; i < 10; i++) {
            guesser.lookUp("ABCDEFGH", phone).andExpect(status().isNotFound());
        }

        guesser.lookUp(code, phone)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value("Demasiados intentos fallidos. Probá de nuevo en unos minutos."));
        client.fromIp("192.0.2.41").lookUp(code, phone).andExpect(status().isOk());
    }

    private ResultActions book(PublicClient from, String phone) throws Exception {
        return from.send("/bookings", body(slot.getId(), 1, phone));
    }

    private static String body(Long slotId, int seats, String phone) {
        return """
                {"slotId":%d,"seats":%d,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slotId, seats, customer(phone));
    }
}
