package com.reservas.api.core.company;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.TestData;

/** Public page of a company: GET /api/v1/public/companies/{slug}, open to visitors without a session. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class PublicCompanyTest {

    private static final String URL = "/api/v1/public/companies/{slug}";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    PublicCompanyTest(MockMvc mvc, TestData data, JdbcTemplate jdbc, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private LocalDate today;
    private Long companyId;
    private String slug;
    private Offering doorToDoor;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        companyId = data.newCompany();
        slug = slugOf(companyId);
        doorToDoor = data.fixedPriceOffering(companyId);
        schedule(doorToDoor, 5, "16:00", "Capital a Rojas");
        schedule(doorToDoor, 1, "03:00", "Rojas a Capital");
        schedule(doorToDoor, 1, "16:00", "Capital a Rojas");
    }

    @Test
    void visitorsWithoutASessionSeeTheBrandAndTheCatalog() throws Exception {
        data.rate(companyId, doorToDoor, "9000.00", today.minusDays(30));
        data.rate(companyId, doorToDoor, "10000.00", today.minusDays(1));
        data.rate(companyId, doorToDoor, "12000.00", today.plusDays(10));
        Offering parcel = data.parcelOffering(companyId, doorToDoor);
        data.rate(companyId, parcel, "MEDIUM", "5000.00", today.minusDays(1));
        data.rate(companyId, parcel, "SMALL", "3000.00", today.minusDays(1));
        data.rate(companyId, parcel, "LARGE", "1000.00", today.plusDays(1));
        data.exclusiveOffering(companyId);

        mvc.perform(get(URL, slug))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.slug").value(slug))
                .andExpect(jsonPath("$.name").value("Test company " + slug.substring(5)))
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.offerings", hasSize(3)))
                // Sorted by name: Paquetería, Puerta a puerta, Viaje exclusivo.
                .andExpect(jsonPath("$.offerings[0].code").value("PARCEL"))
                .andExpect(jsonPath("$.offerings[0].travelsWith").value("Puerta a puerta"))
                .andExpect(jsonPath("$.offerings[0].pricingMode").value("QUOTED"))
                // "From" price: the lowest size in force today (the cheaper one starts tomorrow).
                .andExpect(jsonPath("$.offerings[0].price.amount").value(3000.00))
                .andExpect(jsonPath("$.offerings[1].code").value("DOOR_TO_DOOR"))
                .andExpect(jsonPath("$.offerings[1].pricingMode").value("FIXED"))
                .andExpect(jsonPath("$.offerings[1].price.amount").value(10000.00))
                .andExpect(jsonPath("$.offerings[1].price.currency").value("ARS"))
                .andExpect(jsonPath("$.offerings[1].schedules", hasSize(3)))
                .andExpect(jsonPath("$.offerings[1].schedules[0].dayOfWeek").value(1))
                .andExpect(jsonPath("$.offerings[1].schedules[0].departureTime").value("03:00:00"))
                .andExpect(jsonPath("$.offerings[1].schedules[0].route").value("Rojas a Capital"))
                .andExpect(jsonPath("$.offerings[1].schedules[1].departureTime").value("16:00:00"))
                .andExpect(jsonPath("$.offerings[1].schedules[2].dayOfWeek").value(5))
                .andExpect(jsonPath("$.offerings[2].code").value("EXCLUSIVE"))
                .andExpect(jsonPath("$.offerings[2].pricingMode").value("FIXED"))
                .andExpect(jsonPath("$.offerings[2].price.amount").value(90000.00))
                .andExpect(jsonPath("$.offerings[2].schedules", hasSize(4)))
                .andExpect(jsonPath("$.offerings[2].schedules[0].departureTime").value(nullValue()));
    }

    @Test
    void aFixedPriceOfferingWithoutARateShowsNoPrice() throws Exception {
        mvc.perform(get(URL, slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offerings[0].price").value(nullValue()));
    }

    @Test
    void inactiveOfferingsAndSchedulesAreHidden() throws Exception {
        jdbc.update("UPDATE offering_schedule SET active = false WHERE offering_id = ? AND day_of_week = 5",
                doorToDoor.getId());
        Offering exclusive = data.exclusiveOffering(companyId);
        jdbc.update("UPDATE offering SET status = 'DISABLED' WHERE id = ?", exclusive.getId());

        mvc.perform(get(URL, slug))
                .andExpect(jsonPath("$.offerings", hasSize(1)))
                .andExpect(jsonPath("$.offerings[0].schedules", hasSize(2)));
    }

    @Test
    void neverShowsTheCatalogOfAnotherCompany() throws Exception {
        Long otherId = data.newCompany();
        Offering other = data.exclusiveOffering(otherId);
        data.rate(otherId, data.fixedPriceOffering(otherId), "99999.00", today.minusDays(1));

        mvc.perform(get(URL, slug))
                .andExpect(jsonPath("$.offerings", hasSize(1)))
                .andExpect(jsonPath("$.offerings[0].code").value("DOOR_TO_DOOR"))
                .andExpect(jsonPath("$.offerings[0].price").value(nullValue()));
        mvc.perform(get(URL, slugOf(otherId)))
                .andExpect(jsonPath("$.offerings", hasSize(2)))
                .andExpect(jsonPath("$.offerings[1].code").value(other.getCode()));
    }

    @Test
    void unknownOrInactiveCompaniesAreNotFound() throws Exception {
        jdbc.update("UPDATE company SET active = false WHERE id = ?", companyId);

        mvc.perform(get(URL, slug)).andExpect(status().isNotFound());
        mvc.perform(get(URL, "no-existe")).andExpect(status().isNotFound());
        mvc.perform(get(URL, "Mal Slug!")).andExpect(status().isNotFound());
    }

    @Test
    void theRestOfTheApiStillNeedsASessionAndWritingNeedsCsrf() throws Exception {
        mvc.perform(get("/api/v1/admin/agenda")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/public/anything-else")).andExpect(status().isNotFound());
        // Public writes (bookings) need the CSRF token like every other write.
        mvc.perform(post(URL, slug)).andExpect(status().isForbidden());
    }

    private String slugOf(Long id) {
        return jdbc.queryForObject("SELECT slug FROM company WHERE id = ?", String.class, id);
    }

    private void schedule(Offering offering, int day, String time, String route) {
        jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, route_id,"
                + " capacity) VALUES (?, ?, ?, ?::time, ?, 4)", companyId, offering.getId(), day, time,
                data.route(companyId, route));
    }
}
