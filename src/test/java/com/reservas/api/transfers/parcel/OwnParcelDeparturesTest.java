package com.reservas.api.transfers.parcel;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static com.reservas.api.support.AuthHelper.as;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Parcels on departures of their own: a company that only takes parcels, and one that switches from sharing them. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class OwnParcelDeparturesTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    OwnParcelDeparturesTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Offering parcel;
    private AuthenticatedUser admin;
    private PublicClient client;
    private LocalDate day;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        day = LocalDate.now(clock).plusDays(7);
    }

    @Test
    void aCompanyThatOnlyTakesParcelsWorksFromStartToEnd() throws Exception {
        parcel = data.parcelOffering(companyId);
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(4))
                .andExpect(status().isUnprocessableContent());
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.capacity").value(nullValue()));
        client.read("").andExpect(jsonPath("$.offerings[0].travelsWith").value(nullValue()))
                .andExpect(jsonPath("$.offerings[0].schedules[0].route").value(TestData.ROUTE));

        Long slotId = firstSlot();
        client.read("/parcel-slots").andExpect(jsonPath("$[0].freeSeats").value(nullValue()));
        client.read("/parcel-calendar?from=" + day + "&to=" + day)
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));
        ResultActions requested = request(slotId).andExpect(status().isCreated());
        String code = PublicClient.codeOf(requested);
        Long parcelId = data.parcelId(companyId, code);
        agenda().andExpect(jsonPath("$.slots[0].offeringCode").value("PARCEL"))
                .andExpect(jsonPath("$.slots[0].slot.capacity").value(nullValue()))
                .andExpect(jsonPath("$.slots[0].parcels[0].parcel.bookingCode").value(code));

        send(put("/api/v1/admin/parcels/{id}/quote", parcelId), "{\"price\":5000}").andExpect(status().isOk());
        client.changeStatus(code, "CONFIRMED").andExpect(status().isOk());
        for (String status : new String[] {"PICKED_UP", "COMPLETED"}) {
            send(patch("/api/v1/admin/parcels/{id}", parcelId), "{\"status\":\"" + status + "\"}")
                    .andExpect(status().isOk());
        }

        send(put("/api/v1/admin/slots/{id}/parcel-closure", slotId), "").andExpect(status().isNoContent());
        request(slotId).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Esa salida ya no recibe paquetes."));
    }

    @Test
    void itsDeparturesFollowItsOwnBookingRulesAndBlockedDays() throws Exception {
        parcel = data.parcelOffering(companyId);
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(null))
                .andExpect(status().isCreated());
        Long slotId = firstSlot();

        send(put("/api/v1/admin/offerings/{id}/booking-rules", parcel.getId()),
                "{\"windowDays\":3,\"minNoticeHours\":0,\"maxSeats\":10}").andExpect(status().isOk());
        client.read("/parcel-slots").andExpect(jsonPath("$", empty()));
        request(slotId).andExpect(status().isUnprocessableContent());

        send(put("/api/v1/admin/offerings/{id}/booking-rules", parcel.getId()),
                "{\"windowDays\":10,\"minNoticeHours\":0,\"maxSeats\":10}").andExpect(status().isOk());
        send(post("/api/v1/admin/blocked-periods"),
                "{\"offeringId\":%d,\"startDate\":\"%s\",\"endDate\":\"%s\",\"reason\":\"Feriado\"}"
                        .formatted(parcel.getId(), day, day)).andExpect(status().isCreated());
        client.read("/parcel-slots?from=" + day + "&to=" + day).andExpect(jsonPath("$", empty()));
    }

    /** Passengers cannot take a departure without seats, not even knowing its id. */
    @Test
    void nobodyBooksASeatOnThem() throws Exception {
        data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId);
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(null))
                .andExpect(status().isCreated());

        client.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Av. Siempreviva 742","destinationAddress":"Florida 100",%s}"""
                .formatted(firstSlot(), PublicClient.customer(PublicClient.newPhone())))
                .andExpect(status().isUnprocessableContent());
        client.read("/offerings/{id}/slots", parcel.getId()).andExpect(jsonPath("$", empty()));
        client.read("/offerings/{id}/slots?includeFull=true", parcel.getId()).andExpect(jsonPath("$", empty()));
    }

    @Test
    void theCompanyChoosesOnlyWhileTheServiceIsDisabled() throws Exception {
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        Long sharedSlot = data.slot(companyId, doorToDoor, day, 4).getId();
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(null))
                .andExpect(status().isUnprocessableContent());

        departures(admin, parcel, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("deshabilitado")));
        parcelStatus("CLOSING");
        departures(admin, parcel, false).andExpect(status().isConflict());
        parcelStatus("DISABLED");
        departures(admin, parcel, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.baseOfferingId").value(nullValue()))
                .andExpect(jsonPath("$.shareableOfferingId").value(doorToDoor.getId()))
                .andExpect(jsonPath("$.bookingRules.windowDays").value(60));
        parcelStatus("ENABLED");
        client.read("/parcel-slots").andExpect(jsonPath("$", empty()));
        request(sharedSlot).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Esa salida no lleva paquetes."));
        send(post("/api/v1/admin/offerings/{id}/schedules", parcel.getId()), schedule(null))
                .andExpect(status().isCreated());
        Long ownSlot = firstSlot();

        // Back to sharing: its own departures are gone.
        parcelStatus("CLOSING");
        parcelStatus("DISABLED");
        departures(admin, parcel, true).andExpect(status().isOk());
        parcelStatus("ENABLED");
        client.read("/parcel-slots").andExpect(jsonPath("$[*].id", contains(sharedSlot.intValue())));
        agenda().andExpect(jsonPath("$.slots[*].slot.id", contains(sharedSlot.intValue())));
        request(ownSlot).andExpect(status().isNotFound());
    }

    @Test
    void onlyParcelsChooseAndOnlyTheirCompany() throws Exception {
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        AuthenticatedUser other = data.admin(data.newCompany());

        departures(admin, doorToDoor, false).andExpect(status().isUnprocessableContent());
        departures(other, parcel, false).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/admin/offerings/{id}/departures", parcel.getId()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":false}"))
                .andExpect(status().isUnauthorized());
        send(put("/api/v1/admin/offerings/{id}/departures", parcel.getId()), "{}")
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ helpers

    private Long firstSlot() throws Exception {
        String json = client.read("/parcel-slots").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(json, "$[0].id")).longValue();
    }

    private String schedule(Integer capacity) {
        return "{\"dayOfWeek\":%d,\"departureTime\":\"05:00\",\"routeId\":%d,\"capacity\":%s}"
                .formatted(day.getDayOfWeek().getValue(), data.route(companyId, TestData.ROUTE), capacity);
    }

    private void parcelStatus(String status) throws Exception {
        send(patch("/api/v1/admin/offerings/{id}", parcel.getId()), "{\"status\":\"" + status + "\"}")
                .andExpect(status().isOk());
    }

    private ResultActions departures(AuthenticatedUser user, Offering offering, boolean shared) throws Exception {
        return mvc.perform(put("/api/v1/admin/offerings/{id}/departures", offering.getId()).with(as(user))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"shared\":" + shared + "}"));
    }

    private ResultActions agenda() throws Exception {
        return mvc.perform(get("/api/v1/admin/agenda").param("date", day.toString()).with(as(admin)))
                .andExpect(status().isOk());
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions request(Long slotId) throws Exception {
        return client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA","description":"Caja con repuestos",
                 "size":"SMALL","cashEnvelope":false,
                 "senderName":"Ana","senderPhone":"2475 40-8616",
                 "recipientName":"Luis","recipientPhone":"11 5555-0000",%s}
                """.formatted(slotId, PublicClient.customer(PublicClient.newPhone())));
    }
}
