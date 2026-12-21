package com.reservas.api.core.booking;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Door-to-door flow without an account: rates, slots, booking with a code, lookup and cancellation. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class DoorToDoorBookingFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    DoorToDoorBookingFlowTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private LocalDate today;
    private LocalDate inAWeek;

    private Long companyId;
    private Offering offering;
    private Slot slot;
    private PublicClient client;
    private String phone;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        inAWeek = today.plusDays(7);
        companyId = data.newCompany();
        offering = data.fixedPriceOffering(companyId);
        slot = data.slot(companyId, offering, inAWeek, 4);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
    }

    @Test
    void aCustomerBooksWithoutAnAccountAndGetsACode() throws Exception {
        data.rate(companyId, offering, "15000.00", today);

        book(slot.getId(), 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("DOOR_TO_DOOR"))
                .andExpect(jsonPath("$.booking.code").value(matchesPattern("^[2-9A-HJKMNP-Z]{8}$")))
                .andExpect(jsonPath("$.booking.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.booking.paymentDueAt").isNotEmpty())
                .andExpect(jsonPath("$.booking.appliedPrice").value(30000.00))
                .andExpect(jsonPath("$.booking.route").value("Rojas a Capital"))
                .andExpect(jsonPath("$.booking.customer.name").value(PublicClient.NAME))
                .andExpect(jsonPath("$.booking.customer.phone").value(phone))
                .andExpect(jsonPath("$.transfer.originAddress").value("Av. Siempreviva 742, Rojas"));

        client.read("/offerings/{id}/slots", offering.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].freeSeats").value(2));
    }

    @Test
    void theRateInForceOnTheSlotDateIsUsed() throws Exception {
        data.rate(companyId, offering, "10000.00", today);
        data.rate(companyId, offering, "12000.00", inAWeek);
        data.rate(companyId, offering, "99999.00", inAWeek.plusDays(1));

        book(slot.getId(), 1).andExpect(jsonPath("$.booking.appliedPrice").value(12000.00));
    }

    @Test
    void withoutARateTheBookingIsRejected() throws Exception {
        book(slot.getId(), 1)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El servicio no tiene un precio vigente."));
    }

    @Test
    void moreSeatsThanAvailableIsRejected() throws Exception {
        data.rate(companyId, offering, "15000.00", today);

        book(slot.getId(), 5)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No hay lugares suficientes en esta salida."));
    }

    @Test
    void aDepartedSlotCannotBeBooked() throws Exception {
        Slot yesterday = data.slot(companyId, offering, today.minusDays(1), 4);
        data.rate(companyId, offering, "15000.00", today.minusDays(1));

        book(yesterday.getId(), 1)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida ya partió."));
    }

    @Test
    void theCustomerLooksUpAndCancelsWithCodeAndPhone() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        String code = codeOf(book(slot.getId(), 3));

        // As a person types it: lowercase, with a dash, phone with spaces.
        String typed = (code.substring(0, 4) + "-" + code.substring(4)).toLowerCase();
        client.lookUp(typed, phone.substring(0, 4) + " " + phone.substring(4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.code").value(code))
                .andExpect(jsonPath("$.booking.seats").value(3));

        client.changeStatus(code, phone, "CANCELLED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"));

        client.read("/offerings/{id}/slots", offering.getId())
                .andExpect(jsonPath("$[0].freeSeats").value(4));
    }

    @Test
    void aWrongPhoneOrCodeFindsNothingAndSaysTheSame() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        String code = codeOf(book(slot.getId(), 1));

        for (ResultActions attempt : new ResultActions[] {
                client.lookUp(code, newPhone()),
                client.lookUp("ZZZZZZZZ", phone),
                client.lookUp("not a code", phone),
                client.changeStatus(code, newPhone(), "CANCELLED")}) {
            attempt.andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("No encontramos una reserva con ese código y teléfono."));
        }
    }

    @Test
    void aDoorToDoorBookingCanOnlyBeCancelledByTheCustomer() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        String code = codeOf(book(slot.getId(), 1));

        client.changeStatus(code, phone, "COMPLETED")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se puede cancelar la reserva."));
    }

    @Test
    void anotherCompanyNeverSeesTheseSlotsNorTheBooking() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        String code = codeOf(book(slot.getId(), 1));
        PublicClient outsider = PublicClient.of(mvc, data.slugOf(data.newCompany()));

        outsider.read("/offerings/{id}/slots", offering.getId()).andExpect(status().isNotFound());
        outsider.send("/bookings", body(slot.getId(), 1)).andExpect(status().isNotFound());
        outsider.lookUp(code, phone).andExpect(status().isNotFound());
    }

    @Test
    void onlyAnAdminCanManageRates() throws Exception {
        String body = rateBody("15000.00", today.plusDays(1));

        mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        AuthenticatedUser admin = data.admin(companyId);
        mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rateBody("15000.00", today.minusDays(1))))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void invalidBookingDataIsRejectedPerField() throws Exception {
        client.send("/bookings", """
                        {"seats":0,"customer":{"name":"","phone":"12","email":"no-es-email"}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slotId").exists())
                .andExpect(jsonPath("$.errors.seats").value("Debe reservar al menos 1 lugar"))
                .andExpect(jsonPath("$.errors.originAddress").exists())
                .andExpect(jsonPath("$.errors['customer.name']").value("El nombre es obligatorio"))
                .andExpect(jsonPath("$.errors['customer.phone']").value(startsWith("Ingresá un celular de Argentina")))
                .andExpect(jsonPath("$.errors['customer.email']").value("El email no es válido"));

        client.send("/bookings", "{\"slotId\":1,\"seats\":1,\"originAddress\":\"a\",\"destinationAddress\":\"b\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customer").value("Tus datos son obligatorios"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions book(Long slotId, int seats) throws Exception {
        return client.send("/bookings", body(slotId, seats));
    }

    private String body(Long slotId, int seats) {
        return """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Av. Corrientes 1234, CABA",%s}
                """.formatted(slotId, seats, customer(phone));
    }

    private static String rateBody(String amount, LocalDate validFrom) {
        return """
                {"amount":%s,"validFrom":"%s"}
                """.formatted(amount, validFrom);
    }
}
