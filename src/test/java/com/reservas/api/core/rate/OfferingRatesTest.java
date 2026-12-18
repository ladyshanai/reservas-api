package com.reservas.api.core.rate;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Public view of the rates (no account): GET /api/v1/public/companies/{slug}/offerings/{id}/rates. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class OfferingRatesTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    OfferingRatesTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private LocalDate today;
    private Long companyId;
    private Offering offering;
    private PublicClient client;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        companyId = data.newCompany();
        offering = data.fixedPriceOffering(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
    }

    @Test
    void returnsTheRateInForceAndTheUpcomingOnesButHidesPastRates() throws Exception {
        data.rate(companyId, offering, "9000.00", today.minusDays(30));
        data.rate(companyId, offering, "10000.00", today.minusDays(5));
        data.rate(companyId, offering, "12000.00", today.plusDays(10));

        client.read("/offerings/{id}/rates", offering.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].variant").value("STANDARD"))
                .andExpect(jsonPath("$[0].amount").value(10000.00))
                .andExpect(jsonPath("$[0].validFrom").value(today.minusDays(5).toString()))
                .andExpect(jsonPath("$[0].currency").value("ARS"))
                .andExpect(jsonPath("$[0].id").doesNotExist())
                .andExpect(jsonPath("$[1].amount").value(12000.00))
                .andExpect(jsonPath("$[1].validFrom").value(today.plusDays(10).toString()));
    }

    @Test
    void aRateStartingTodayIsTheOneInForce() throws Exception {
        data.rate(companyId, offering, "10000.00", today.minusDays(5));
        data.rate(companyId, offering, "11000.00", today);

        client.read("/offerings/{id}/rates", offering.getId())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(11000.00));
    }

    @Test
    void anOfferingWithoutRatesHasAnEmptyList() throws Exception {
        client.read("/offerings/{id}/rates", offering.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void parcelsHaveABasePricePerSize() throws Exception {
        Offering parcel = data.parcelOffering(companyId, offering);
        data.rate(companyId, parcel, "SMALL", "3000.00", today.minusDays(10));
        data.rate(companyId, parcel, "SMALL", "3500.00", today.minusDays(2));
        data.rate(companyId, parcel, "LARGE", "9000.00", today.plusDays(3));

        client.read("/offerings/{id}/rates", parcel.getId())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].variant").value("SMALL"))
                .andExpect(jsonPath("$[0].amount").value(3500.00))
                .andExpect(jsonPath("$[1].variant").value("LARGE"))
                .andExpect(jsonPath("$[1].validFrom").value(today.plusDays(3).toString()));
    }

    @Test
    void offeringsOfAnotherCompanyAreNotFound() throws Exception {
        Long otherCompany = data.newCompany();
        Offering otherOffering = data.fixedPriceOffering(otherCompany);
        data.rate(otherCompany, otherOffering, "10000.00", today);

        client.read("/offerings/{id}/rates", otherOffering.getId())
                .andExpect(status().isNotFound());
    }

    @Test
    void isPublicButOnlyForReading() throws Exception {
        client.read("/offerings/{id}/rates", offering.getId()).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/offerings/{id}/rates", offering.getId())).andExpect(status().isUnauthorized());
    }
}
