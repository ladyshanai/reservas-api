package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** "No se aceptan más paquetes": the company closes a departure to new parcels. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ParcelIntakeClosureTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    ParcelIntakeClosureTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Offering doorToDoor;
    private Slot slot;
    private AuthenticatedUser customer;
    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        customer = data.customer(companyId);
        admin = data.admin(companyId);
    }

    @Test
    void aClosedDepartureTakesNoNewParcelsButKeepsTheRequestedOnes() throws Exception {
        Long parcelId = idOf(requestParcel(slot.getId()).andExpect(status().isCreated()));

        close(admin, slot.getId()).andExpect(status().isNoContent());
        close(admin, slot.getId()).andExpect(status().isNoContent()); // idempotent

        openSlots().andExpect(jsonPath("$", empty()));
        agendaClosedFlag().andExpect(jsonPath("$.slots[0].parcelsClosed").value(true));
        requestParcel(slot.getId())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Esa salida ya no recibe paquetes."));
        // The parcel requested before the closure goes on as usual.
        mvc.perform(put("/api/v1/admin/parcels/{id}/quote", parcelId).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":5000}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/parcels/{id}", parcelId).with(as(customer)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        // Passengers are not affected.
        mvc.perform(get("/api/v1/offerings/{id}/slots", doorToDoor.getId()).with(as(customer)))
                .andExpect(jsonPath("$[*].id", contains(slot.getId().intValue())));

        reopen(admin, slot.getId()).andExpect(status().isNoContent());
        reopen(admin, slot.getId()).andExpect(status().isNoContent()); // idempotent
        openSlots().andExpect(jsonPath("$[*].id", contains(slot.getId().intValue())));
        agendaClosedFlag().andExpect(jsonPath("$.slots[0].parcelsClosed").value(false));
        requestParcel(slot.getId()).andExpect(status().isCreated());
    }

    @Test
    void aDepartureFullOfPassengersStillTakesParcels() throws Exception {
        Slot full = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(8), 0);

        mvc.perform(get("/api/v1/offerings/{id}/slots", doorToDoor.getId()).with(as(customer)))
                .andExpect(jsonPath("$[*].id", contains(slot.getId().intValue())));
        openSlots().andExpect(jsonPath("$[*].id", contains(slot.getId().intValue(), full.getId().intValue())));
        requestParcel(full.getId()).andExpect(status().isCreated());
    }

    @Test
    void departedAndBlockedDeparturesAreNotListed() throws Exception {
        data.slot(companyId, doorToDoor, LocalDate.now(clock).minusDays(1), 4);
        Slot blocked = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(9), 4);
        data.blockDay(companyId, blocked.getDate());

        openSlots().andExpect(jsonPath("$[*].id", contains(slot.getId().intValue())));
    }

    @Test
    void blockingADayStillDeletesAnEmptyClosedDeparture() throws Exception {
        close(admin, slot.getId()).andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/admin/blocked-periods").with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"%s\",\"endDate\":\"%s\",\"reason\":\"Feriado\"}"
                                .formatted(slot.getDate(), slot.getDate())))
                .andExpect(status().isCreated());
        close(admin, slot.getId()).andExpect(status().isNotFound());
    }

    @Test
    void onlyDoorToDoorDeparturesCanBeClosed() throws Exception {
        Offering exclusive = data.exclusiveOffering(companyId);
        Slot other = data.slot(companyId, exclusive, LocalDate.now(clock).plusDays(7), 4);

        close(admin, other.getId())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Los paquetes solo viajan en las salidas del puerta a puerta."));
        close(admin, 999_999_999L).andExpect(status().isNotFound());
    }

    @Test
    void onlyTheAdminOfTheCompanyClosesItsDepartures() throws Exception {
        Long otherCompany = data.newCompany();
        AuthenticatedUser otherAdmin = data.admin(otherCompany);

        close(customer, slot.getId()).andExpect(status().isForbidden());
        reopen(customer, slot.getId()).andExpect(status().isForbidden());
        close(otherAdmin, slot.getId()).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/admin/slots/{id}/parcel-closure", slot.getId()).with(as(admin)))
                .andExpect(status().isForbidden()); // no CSRF token
        openSlots().andExpect(jsonPath("$[*].id", contains(slot.getId().intValue())));
        mvc.perform(get("/api/v1/parcels/slots")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions close(AuthenticatedUser user, Long slotId) throws Exception {
        return mvc.perform(put("/api/v1/admin/slots/{id}/parcel-closure", slotId).with(as(user)).with(csrf()));
    }

    private ResultActions reopen(AuthenticatedUser user, Long slotId) throws Exception {
        return mvc.perform(delete("/api/v1/admin/slots/{id}/parcel-closure", slotId).with(as(user)).with(csrf()));
    }

    private ResultActions agendaClosedFlag() throws Exception {
        return mvc.perform(get("/api/v1/admin/agenda").param("date", slot.getDate().toString()).with(as(admin)))
                .andExpect(status().isOk());
    }

    private ResultActions openSlots() throws Exception {
        return mvc.perform(get("/api/v1/parcels/slots").with(as(customer))).andExpect(status().isOk());
    }

    private ResultActions requestParcel(Long slotId) throws Exception {
        return mvc.perform(post("/api/v1/parcels").with(as(customer)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"slotId":%d,"type":"SHIPMENT","originAddress":"Av. Siempreviva 742, Rojas",
                         "destinationAddress":"Florida 100, CABA","description":"Caja con repuestos",
                         "size":"SMALL","cashEnvelope":false,
                         "senderName":"Ana","senderPhone":"2475 40-8616",
                         "recipientName":"Luis","recipientPhone":"11 5555-0000"}
                        """.formatted(slotId)));
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
