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

/** The customer's phone is the same number however it is typed: when booking, looking up and counting limits. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class CustomerPhoneFormatTest {

    private static final String INVALID_PHONE =
            "Ingresá un celular de Argentina con código de área, sin 0 ni 15. Por ejemplo: 2475 408616.";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    CustomerPhoneFormatTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Slot slot;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(clock);
        Long companyId = data.newCompany();
        Offering offering = data.fixedPriceOffering(companyId);
        data.rate(companyId, offering, "15000.00", today);
        slot = data.slot(companyId, offering, today.plusDays(7), 20);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    @Test
    void aBookingMadeWithOneFormatIsFoundWithAnother() throws Exception {
        String phone = newPhone();
        String number = phone.substring(2);
        String code = codeOf(book(client, "+54 9 11 " + number)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.customer.phone").value(phone)));

        client.lookUp(code, "011 15 " + number.substring(0, 4) + "-" + number.substring(4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.code").value(code));
        client.lookUp(code, phone).andExpect(status().isOk());
        client.changeStatus(code, "(11) 15 " + number, "CANCELLED").andExpect(status().isOk());
    }

    @Test
    void aWrongPhoneGetsTheSameAnswerAsAWrongCode() throws Exception {
        String code = codeOf(book(client, newPhone()));

        client.fromIp("192.0.2.60").lookUp(code, newPhone())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No encontramos una reserva con ese código y teléfono."));
        client.fromIp("192.0.2.60").lookUp(code, "no es un teléfono")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No encontramos una reserva con ese código y teléfono."));
    }

    @Test
    void writingThePhoneDifferentlyDoesNotDodgeTheDailyLimit() throws Exception {
        String phone = newPhone();
        String number = phone.substring(2);
        String[] formats = {phone, "+54 9 11 " + number, "011 15 " + number, "11-" + number};
        for (int i = 0; i < formats.length; i++) {
            book(client.fromIp("192.0.2." + (70 + i)), formats[i]).andExpect(status().isCreated());
        }

        book(client.fromIp("192.0.2.80"), "0054 9 11 15 " + number).andExpect(status().isTooManyRequests());
    }

    @Test
    void aPhoneWithoutAreaCodeIsRejectedWithAClearMessage() throws Exception {
        book(client, "15 408616")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['customer.phone']").value(INVALID_PHONE));
        book(client, "+598 99 123 456")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['customer.phone']").value(INVALID_PHONE));
    }

    private ResultActions book(PublicClient from, String phone) throws Exception {
        return from.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), customer(phone)));
    }
}
