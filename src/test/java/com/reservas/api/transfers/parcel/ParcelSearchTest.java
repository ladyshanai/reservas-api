package com.reservas.api.transfers.parcel;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.LocalDate;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Paquetes" in the panel: search, status filter, counters and pages, all done by the database. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ParcelSearchTest {

    private static final String URL = "/api/v1/admin/parcel-searches";
    private static final String ANA_PHONE = "2474111222";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    ParcelSearchTest(MockMvc mvc, TestData data, Clock clock) {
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
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        day = LocalDate.now(clock).plusDays(7);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "perez", "Pérez  ANA", "ÑANDÚ", "nandu", "2474 111-222", "111222"})
    void findsAParcelByNameOrPhoneHoweverItIsTyped(String text) throws Exception {
        request(day, "Ana Pérez Ñandú", ANA_PHONE);

        search(text, null, 0, 20).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Gómez", "Ana Gómez", "11", "2474 999", "%", "_", "-", "' or 1=1 --"})
    void doesNotFindWhatDoesNotMatch(String text) throws Exception {
        request(day, "Ana Pérez Ñandú", ANA_PHONE);

        search(text, null, 0, 20).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void findsAParcelByItsCodeAsItIsShown() throws Exception {
        String code = codeOf(request(day, "Ana Pérez", ANA_PHONE));
        request(day.plusDays(2), "Juan Gómez", PublicClient.newPhone());

        search(code.substring(0, 4).toLowerCase() + " " + code.substring(4), null, 0, 20)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].parcel.bookingCode").value(code));
    }

    @Test
    void countsEveryStatusOfTheSearchAndFiltersByOne() throws Exception {
        Long quoted = data.parcelId(companyId, codeOf(request(day, "Ana Pérez", ANA_PHONE)));
        request(day.plusDays(1), "Ana López", PublicClient.newPhone());
        request(day.plusDays(2), "Juan Gómez", PublicClient.newPhone());
        mvc.perform(put("/api/v1/admin/parcels/{id}/quote", quoted).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":5000}")).andExpect(status().isOk());

        search("ana", "QUOTED", 0, 20)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].parcel.id").value(quoted))
                .andExpect(jsonPath("$.items[0].customer.name").value("Ana Pérez"))
                .andExpect(jsonPath("$.countByStatus.QUOTED").value(1))
                .andExpect(jsonPath("$.countByStatus.REQUESTED").value(1))
                .andExpect(jsonPath("$.countByStatus.CANCELLED").doesNotExist());
    }

    @Test
    void sendsOnePageAtATimeByNearestDateAndNeverAnEmptyOne() throws Exception {
        request(day.plusDays(2), "Tercera", PublicClient.newPhone());
        request(day, "Primera", PublicClient.newPhone());
        request(day.plusDays(1), "Segunda", PublicClient.newPhone());

        search(null, "REQUESTED", 0, 2)
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].customer.name").value("Primera"))
                .andExpect(jsonPath("$.items[1].customer.name").value("Segunda"));
        search(null, "REQUESTED", 9, 2)
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items[0].customer.name").value("Tercera"));
        // All of them together work as a history: newest first.
        search(null, null, 0, 2).andExpect(jsonPath("$.items[0].customer.name").value("Tercera"));
    }

    @Test
    void filtersByTravelDatesBothIncludedAndEitherOneOpen() throws Exception {
        request(day, "Primera", PublicClient.newPhone());
        request(day.plusDays(1), "Segunda", PublicClient.newPhone());
        request(day.plusDays(2), "Tercera", PublicClient.newPhone());

        searchDates(null, day.plusDays(1), day.plusDays(2)).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.countByStatus.REQUESTED").value(2));
        searchDates(null, day.plusDays(1), day.plusDays(1)).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].customer.name").value("Segunda"));
        searchDates(null, day.plusDays(2), null).andExpect(jsonPath("$.total").value(1));
        searchDates(null, null, day.plusDays(1)).andExpect(jsonPath("$.total").value(2));
        searchDates("primera", day.plusDays(1), null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void rejectsDatesThatEndBeforeTheyStart() throws Exception {
        searchDates(null, day, day.minusDays(1)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La fecha «Hasta» no puede ser anterior a «Desde»."));
    }

    @Test
    void isOnlyForTheAdminOfThatCompany() throws Exception {
        request(day, "Ana Pérez", ANA_PHONE);

        Long otherId = data.newCompany();
        data.parcelOffering(otherId, data.fixedPriceOffering(otherId));
        mvc.perform(post(URL).with(as(data.admin(otherId))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"page\":0,\"size\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.countByStatus").isEmpty());
        mvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"page\":0,\"size\":20}")).andExpect(status().isUnauthorized());
        mvc.perform(post(URL).with(as(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"page\":0,\"size\":20}")).andExpect(status().isForbidden());
    }

    @Test
    void rejectsPagesOutOfBounds() throws Exception {
        search(null, null, -1, 20).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.page").exists());
        search(null, null, 0, 101).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").exists());
        search("a".repeat(121), null, 0, 20).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions search(String text, String status, int page, int size) throws Exception {
        return mvc.perform(post(URL).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":%s,\"status\":%s,\"page\":%d,\"size\":%d}"
                        .formatted(quoted(text), quoted(status), page, size)));
    }

    private ResultActions searchDates(String text, LocalDate from, LocalDate to) throws Exception {
        return mvc.perform(post(URL).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":%s,\"from\":%s,\"to\":%s,\"page\":0,\"size\":20}".formatted(quoted(text),
                        quoted(from == null ? null : from.toString()), quoted(to == null ? null : to.toString()))));
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private ResultActions request(LocalDate date, String name, String phone) throws Exception {
        Long slotId = data.slot(companyId, doorToDoor, date, 4).getId();
        return client.send("/parcels", """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"A 1","destinationAddress":"B 2",
                 "description":"Caja","size":"SMALL","cashEnvelope":false,"senderName":"Ana",
                 "senderPhone":"2475408616","recipientName":"Luis","recipientPhone":"1155550000",%s}"""
                .formatted(slotId, PublicClient.customer(phone).replaceFirst("\"name\":\"[^\"]*\"",
                        "\"name\":\"" + name + "\""))).andExpect(status().isCreated());
    }
}
