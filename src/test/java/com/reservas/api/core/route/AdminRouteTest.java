package com.reservas.api.core.route;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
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
import java.util.List;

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

/** The routes of a company, and what they change in its schedules, departures and prices. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class AdminRouteTest {

    private static final String ROUTES = "/api/v1/admin/routes";

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    AdminRouteTest(MockMvc mvc, TestData data, Clock clock) {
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
        admin = data.admin(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        day = LocalDate.now(clock).plusDays(7);
    }

    // ------------------------------------------------------------------ routes

    @Test
    void theCompanyCreatesAndEditsItsRoutes() throws Exception {
        Long id = idOf(send(post(ROUTES), route("  Junín a Rosario ", true)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Junín a Rosario"))
                .andExpect(jsonPath("$.onRequest").value(true))
                .andExpect(jsonPath("$.active").value(true)));

        update(id, "Junín a Rosario centro", false).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        list(admin).andExpect(jsonPath("$[*].name", contains("Junín a Rosario centro")));
    }

    @Test
    void twoRoutesCannotShareTheirName() throws Exception {
        create("Junín a Rosario");
        Long other = create("Rosario a Junín");

        send(post(ROUTES), route("JUNÍN A ROSARIO", false)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya hay un recorrido con ese nombre."));
        update(other, "Junín a Rosario", true).andExpect(status().isConflict());
        update(other, "rosario a junín", true).andExpect(status().isOk());
    }

    @Test
    void aRouteNeedsAllItsData() throws Exception {
        send(post(ROUTES), "{}").andExpect(status().isBadRequest());
        send(post(ROUTES), route(" ", false)).andExpect(status().isBadRequest());
        send(post(ROUTES), route("x".repeat(81), false)).andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheAdminOfTheCompanyReachesItsRoutes() throws Exception {
        Long id = create("Junín a Rosario");
        AuthenticatedUser other = data.admin(data.newCompany());

        list(other).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(json(put(ROUTES + "/{id}", id), route("Robado", false, true)).with(as(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get(ROUTES)).andExpect(status().isUnauthorized());
        mvc.perform(json(post(ROUTES), route("Otro", false))).andExpect(status().isUnauthorized());
        mvc.perform(post(ROUTES).with(as(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(route("Otro", false))).andExpect(status().isForbidden()); // no CSRF token
        list(admin).andExpect(jsonPath("$[0].name").value("Junín a Rosario"));
    }

    // ------------------------------------------------------------------ schedules and departures

    @Test
    void renamingReachesTheDeparturesThatHaveNotLeft() throws Exception {
        Long id = data.route(companyId, TestData.ROUTE);
        data.slot(companyId, doorToDoor, day, 4);
        data.slot(companyId, doorToDoor, LocalDate.now(clock).minusDays(1), 4);

        update(id, "Rojas a Retiro", true).andExpect(status().isOk());

        agenda(day).andExpect(jsonPath("$.slots[0].slot.route").value("Rojas a Retiro"));
        agenda(LocalDate.now(clock).minusDays(1)).andExpect(jsonPath("$.slots[0].slot.route").value(TestData.ROUTE));
    }

    @Test
    void aRouteInUseByAScheduleCannotBeDeactivated() throws Exception {
        Long id = create("Junín a Rosario");
        Long scheduleId = idOf(schedule(id).andExpect(status().isCreated())
                .andExpect(jsonPath("$.route").value("Junín a Rosario")));

        update(id, "Junín a Rosario", false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Hay horarios activos de «Puerta a puerta» con este recorrido:"
                        + " cambialos o desactivalos primero."));
        activate(scheduleId, false).andExpect(status().isOk());
        update(id, "Junín a Rosario", false).andExpect(status().isOk());
        activate(scheduleId, true).andExpect(status().isNotFound());
        schedule(id).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El recorrido no está disponible."));
    }

    @Test
    void aScheduleCannotUseTheRouteOfAnotherCompany() throws Exception {
        Long foreign = data.route(data.newCompany(), "Ajeno");
        Long scheduleId = idOf(schedule(create("Propio")).andExpect(status().isCreated()));

        schedule(foreign).andExpect(status().isNotFound());
        send(put("/api/v1/admin/schedules/{id}", scheduleId),
                "{\"departureTime\":\"05:00\",\"routeId\":%d,\"capacity\":4}".formatted(foreign))
                .andExpect(status().isNotFound());
        rate(foreign, "1000").andExpect(status().isNotFound());
    }

    @Test
    void changingTheRouteOfAScheduleMovesItsDepartures() throws Exception {
        Long scheduleId = idOf(schedule(create("Primero")));
        Long second = create("Segundo");

        send(put("/api/v1/admin/schedules/{id}", scheduleId),
                "{\"departureTime\":\"05:00\",\"routeId\":%d,\"capacity\":4}".formatted(second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedule.route").value("Segundo"));

        agenda(day).andExpect(jsonPath("$.slots[*].slot.route", contains("Segundo")));
    }

    // ------------------------------------------------------------------ prices

    @Test
    void aRouteWithItsOwnPriceIsChargedThatOneAndTheOthersTheGeneralOne() throws Exception {
        LocalDate today = LocalDate.now(clock);
        Long expensive = data.route(companyId, TestData.ROUTE);
        data.rate(companyId, doorToDoor, "10000.00", today);
        rate(expensive, "18000").andExpect(status().isCreated()).andExpect(jsonPath("$.routeId").value(expensive));
        rate(expensive, "19000").andExpect(status().isConflict());
        Long slotId = data.slot(companyId, doorToDoor, day, 4).getId();
        Long scheduleId = idOf(schedule(create("Barato")));

        book(slotId).andExpect(status().isCreated()).andExpect(jsonPath("$.booking.appliedPrice").value(36000.00));
        String slots = client.read("/offerings/{id}/slots", doorToDoor.getId()).andReturn().getResponse()
                .getContentAsString();
        Number cheap = JsonPath.<List<Number>>read(slots, "$[?(@.route=='Barato')].id").getFirst();
        book(cheap.longValue()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.appliedPrice").value(20000.00));

        // Only the routes on sale: the first one is not in any schedule.
        client.read("/offerings/{id}/rates", doorToDoor.getId()).andExpect(jsonPath("$", hasSize(1)));
        client.read("").andExpect(jsonPath("$.offerings[0].price.amount").value(10000.00))
                .andExpect(jsonPath("$.offerings[0].priceVaries").value(false));
        activate(scheduleId, false).andExpect(status().isOk());
        schedule(expensive).andExpect(status().isCreated());
        client.read("/offerings/{id}/rates", doorToDoor.getId()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].routeId").value(expensive));
        client.read("").andExpect(jsonPath("$.offerings[0].price.amount").value(18000.00));
    }

    @Test
    void theHomePageWarnsAboutARouteOnSaleWithoutAPrice() throws Exception {
        Long priced = create("Con precio");
        schedule(priced).andExpect(status().isCreated());
        rate(priced, "18000").andExpect(status().isCreated());
        withoutRate().andExpect(jsonPath("$.pending.offeringsWithoutRate", hasSize(0)));

        send(post("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()),
                "{\"dayOfWeek\":1,\"departureTime\":\"09:00\",\"routeId\":%d,\"capacity\":4}"
                        .formatted(create("Sin precio"))).andExpect(status().isCreated());
        withoutRate().andExpect(jsonPath("$.pending.offeringsWithoutRate[0].name").value("Puerta a puerta"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions withoutRate() throws Exception {
        return mvc.perform(get("/api/v1/admin/dashboard").with(as(admin))).andExpect(status().isOk());
    }

    private Long create(String name) throws Exception {
        return idOf(send(post(ROUTES), route(name, false)).andExpect(status().isCreated()));
    }

    private ResultActions update(Long id, String name, boolean active) throws Exception {
        return send(put(ROUTES + "/{id}", id), route(name, false, active));
    }

    private ResultActions list(AuthenticatedUser user) throws Exception {
        return mvc.perform(get(ROUTES).with(as(user))).andExpect(status().isOk());
    }

    private ResultActions schedule(Long routeId) throws Exception {
        return send(post("/api/v1/admin/offerings/{id}/schedules", doorToDoor.getId()),
                "{\"dayOfWeek\":%d,\"departureTime\":\"05:00\",\"routeId\":%d,\"capacity\":4}"
                        .formatted(day.getDayOfWeek().getValue(), routeId));
    }

    private ResultActions activate(Long scheduleId, boolean active) throws Exception {
        return send(patch("/api/v1/admin/schedules/{id}", scheduleId), "{\"active\":%s}".formatted(active));
    }

    private ResultActions rate(Long routeId, String amount) throws Exception {
        return send(post("/api/v1/admin/offerings/{id}/rates", doorToDoor.getId()),
                "{\"routeId\":%d,\"amount\":%s,\"validFrom\":\"%s\"}".formatted(routeId, amount,
                        LocalDate.now(clock)));
    }

    private ResultActions book(Long slotId) throws Exception {
        return client.send("/bookings", """
                {"slotId":%d,"seats":2,"originAddress":"Av. Siempreviva 742","destinationAddress":"Florida 100",%s}"""
                .formatted(slotId, PublicClient.customer(PublicClient.newPhone())));
    }

    private ResultActions agenda(LocalDate date) throws Exception {
        return mvc.perform(get("/api/v1/admin/agenda").param("date", date.toString()).with(as(admin)))
                .andExpect(status().isOk());
    }

    private static String route(String name, boolean onRequest) {
        return "{\"name\":\"%s\",\"origin\":\"Junín\",\"destination\":\"Rosario\",\"onRequest\":%s}"
                .formatted(name, onRequest);
    }

    private static String route(String name, boolean onRequest, boolean active) {
        return route(name, onRequest).replace("}", ",\"active\":%s}".formatted(active));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(json(request, body).with(as(admin)));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
