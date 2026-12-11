package com.reservas.api.core.booking;

import static com.reservas.api.support.AuthHelper.as;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.TestData;

/** End-to-end door-to-door flow: rates, available slots, booking, cancellation and access rules. */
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
    private AuthenticatedUser customer;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        inAWeek = today.plusDays(7);
        companyId = data.newCompany();
        offering = data.fixedPriceOffering(companyId);
        slot = data.slot(companyId, offering, inAWeek, 4);
        customer = data.customer(companyId);
    }

    @Test
    void aCustomerBooksAndPaysRateTimesSeats() throws Exception {
        data.rate(companyId, offering, "15000.00", today);

        book(customer, slot.getId(), 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.appliedPrice").value(30000.00))
                .andExpect(jsonPath("$.route").value("Rojas a Capital"));

        mvc.perform(get("/api/v1/offerings/{id}/slots", offering.getId()).with(as(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].freeSeats").value(2));
    }

    @Test
    void theRateInForceOnTheSlotDateIsUsed() throws Exception {
        data.rate(companyId, offering, "10000.00", today);
        data.rate(companyId, offering, "12000.00", inAWeek);
        data.rate(companyId, offering, "99999.00", inAWeek.plusDays(1));

        book(customer, slot.getId(), 1).andExpect(jsonPath("$.appliedPrice").value(12000.00));
    }

    @Test
    void withoutARateTheBookingIsRejected() throws Exception {
        book(customer, slot.getId(), 1)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("El servicio no tiene un precio vigente."));
    }

    @Test
    void moreSeatsThanAvailableIsRejected() throws Exception {
        data.rate(companyId, offering, "15000.00", today);

        book(customer, slot.getId(), 5)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No hay lugares suficientes en esta salida."));
    }

    @Test
    void aDepartedSlotCannotBeBooked() throws Exception {
        Slot yesterday = data.slot(companyId, offering, today.minusDays(1), 4);
        data.rate(companyId, offering, "15000.00", today.minusDays(1));

        book(customer, yesterday.getId(), 1)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida ya partió."));
    }

    @Test
    void cancellingReleasesTheSeats() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        Long bookingId = idOf(book(customer, slot.getId(), 3));

        cancel(customer, bookingId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/v1/offerings/{id}/slots", offering.getId()).with(as(customer)))
                .andExpect(jsonPath("$[0].freeSeats").value(4));
    }

    @Test
    void anotherCustomersBookingAnswers404() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        Long bookingId = idOf(book(customer, slot.getId(), 1));
        AuthenticatedUser otherCustomer = data.customer(companyId);

        cancel(otherCustomer, bookingId).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/bookings").with(as(otherCustomer)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aCustomerOfAnotherCompanyCannotSeeOrBookTheseSlots() throws Exception {
        data.rate(companyId, offering, "15000.00", today);
        AuthenticatedUser outsider = data.customer(data.newCompany());

        mvc.perform(get("/api/v1/offerings/{id}/slots", offering.getId()).with(as(outsider)))
                .andExpect(status().isNotFound());
        book(outsider, slot.getId(), 1).andExpect(status().isNotFound());
    }

    @Test
    void onlyAnAdminCanManageRates() throws Exception {
        String body = rateBody("15000.00", today.plusDays(1));

        mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(as(customer)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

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
        mvc.perform(post("/api/v1/bookings").with(as(customer)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"seats\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slotId").exists())
                .andExpect(jsonPath("$.errors.seats").value("Debe reservar al menos 1 lugar"))
                .andExpect(jsonPath("$.errors.originAddress").exists());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions book(AuthenticatedUser user, Long slotId, int seats) throws Exception {
        String body = """
                {"slotId":%d,"seats":%d,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Av. Corrientes 1234, CABA"}
                """.formatted(slotId, seats);
        return mvc.perform(post("/api/v1/bookings").with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions cancel(AuthenticatedUser user, Long bookingId) throws Exception {
        return mvc.perform(patch("/api/v1/bookings/{id}", bookingId).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"));
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static String rateBody(String amount, LocalDate validFrom) {
        return """
                {"amount":%s,"validFrom":"%s"}
                """.formatted(amount, validFrom);
    }
}
