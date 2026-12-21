package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;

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

/**
 * Public month calendars of the three booking pages: AVAILABLE (green), FULL (red);
 * days without service are not listed (grey). Only date and status ever leave the server.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class BookingCalendarTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    BookingCalendarTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Offering doorToDoor;
    private PublicClient client;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        doorToDoor = data.fixedPriceOffering(companyId);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        today = LocalDate.now(clock);
    }

    @Test
    void doorToDoorDayIsAvailableWhileOneDepartureHasSeatsAndFullWhenNoneHas() throws Exception {
        LocalDate mixed = today.plusDays(3);
        LocalDate full = today.plusDays(4);
        data.slot(companyId, doorToDoor, mixed, LocalTime.of(3, 0), 0);
        data.slot(companyId, doorToDoor, mixed, LocalTime.of(15, 0), 2);
        data.slot(companyId, doorToDoor, full, 0);

        doorToDoorCalendar(today, today.plusDays(30))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].date").value(mixed.toString()))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[1].date").value(full.toString()))
                .andExpect(jsonPath("$[1].status").value("FULL"))
                // Only date and status: nothing about seats or customers.
                .andExpect(jsonPath("$[0].freeSeats").doesNotExist());
    }

    @Test
    void doorToDoorCalendarOnlyShowsTheAskedRangeAndNoOtherCompany() throws Exception {
        data.slot(companyId, doorToDoor, today.plusDays(40), 4);
        Long otherCompany = data.newCompany();
        Offering otherDoorToDoor = data.fixedPriceOffering(otherCompany);
        data.slot(otherCompany, otherDoorToDoor, today.plusDays(5), 4);

        doorToDoorCalendar(today, today.plusDays(30)).andExpect(jsonPath("$", empty()));
        // Another company's offering is not reachable through this company's slug.
        client.read("/offerings/{id}/calendar?from={from}&to={to}", otherDoorToDoor.getId(), today, today.plusDays(30))
                .andExpect(status().isNotFound());
    }

    @Test
    void parcelDayIsFullWhenTheCompanyClosedItsDeparturesAndBlockedDaysAreLeftOut() throws Exception {
        data.parcelOffering(companyId, doorToDoor);
        Slot open = data.slot(companyId, doorToDoor, today.plusDays(2), 0); // full of passengers: still takes parcels
        Slot closed = data.slot(companyId, doorToDoor, today.plusDays(3), 4);
        LocalDate blocked = today.plusDays(4);
        data.slot(companyId, doorToDoor, blocked, 4);
        data.blockDay(companyId, blocked);
        mvc.perform(put("/api/v1/admin/slots/{id}/parcel-closure", closed.getId())
                        .with(as(data.admin(companyId))).with(csrf()))
                .andExpect(status().isNoContent());

        client.read("/parcel-calendar?from={from}&to={to}", today, today.plusDays(30))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].date", contains(open.getDate().toString(), closed.getDate().toString())))
                .andExpect(jsonPath("$[*].status", contains("AVAILABLE", "FULL")));
    }

    @Test
    void exclusiveDayIsFullOnceATripHoldsItAndDisabledOrBlockedDaysAreLeftOut() throws Exception {
        data.exclusiveOffering(companyId); // Tuesday, Thursday, Saturday and Sunday
        LocalDate tuesday = today.with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        LocalDate thursday = tuesday.plusDays(2);
        LocalDate saturday = tuesday.plusDays(4);
        data.blockDay(companyId, saturday);
        bookExclusive(tuesday);

        client.read("/exclusive-trips/calendar?from={from}&to={to}", tuesday.minusDays(1), saturday)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].date", contains(tuesday.toString(), thursday.toString())))
                .andExpect(jsonPath("$[*].status", contains("FULL", "AVAILABLE")));
    }

    @Test
    void exclusiveCalendarStartsTomorrow() throws Exception {
        data.exclusiveOffering(companyId);

        client.read("/exclusive-trips/calendar?from={from}&to={to}", today.minusDays(10), today)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void rangesAreCappedAndRequired() throws Exception {
        data.exclusiveOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);

        for (String path : new String[] {"/offerings/" + doorToDoor.getId() + "/calendar", "/parcel-calendar",
                "/exclusive-trips/calendar"}) {
            client.read(path + "?from={from}&to={to}", today, today.plusDays(91))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("El rango de fechas debe ser válido y de hasta 90 días."));
            client.read(path + "?from={from}&to={to}", today, today.minusDays(1))
                    .andExpect(status().isUnprocessableContent());
            client.read(path).andExpect(status().isBadRequest());
        }
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions doorToDoorCalendar(LocalDate from, LocalDate to) throws Exception {
        return client.read("/offerings/{id}/calendar?from={from}&to={to}", doorToDoor.getId(), from, to)
                .andExpect(status().isOk());
    }

    private void bookExclusive(LocalDate date) throws Exception {
        client.send("/exclusive-trips", """
                {"date":"%s","requestedTime":"08:00","direction":"OUTBOUND","passengers":2,
                 "originAddress":"Av. Siempreviva 742, Rojas","destinationAddress":"Aeroparque, CABA",%s}
                """.formatted(date, customer(newPhone()))).andExpect(status().isCreated());
    }
}
