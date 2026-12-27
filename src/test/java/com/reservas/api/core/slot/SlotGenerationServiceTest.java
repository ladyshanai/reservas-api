package com.reservas.api.core.slot;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.service.SlotGenerationService;
import com.reservas.api.support.TestData;

/** Slots are generated from the weekly rules, skip blocked days and are never duplicated. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestData.class})
class SlotGenerationServiceTest {

    private final TestData data;
    private final TenantContext tenantContext;
    private final SlotGenerationService generation;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    SlotGenerationServiceTest(TestData data,
                              TenantContext tenantContext,
                              SlotGenerationService generation,
                              JdbcTemplate jdbc,
                              Clock clock) {
        this.data = data;
        this.tenantContext = tenantContext;
        this.generation = generation;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Test
    void generatesMondaySlotsSkippingABlockedDayAndIsIdempotent() {
        Long companyId = data.newCompany();
        Offering offering = data.fixedPriceOffering(companyId);
        // Rules and blocked days are configuration data: inserted as the admin panel will do.
        jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, route_id, capacity)"
                + " VALUES (?, ?, 1, '03:00', ?, 4)", companyId, offering.getId(), data.route(companyId, "Rojas a Capital"));
        LocalDate today = LocalDate.now(clock);
        LocalDate nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        jdbc.update("INSERT INTO blocked_period (company_id, start_date, end_date, reason) VALUES (?, ?, ?, 'Feriado')",
                companyId, nextMonday, nextMonday);

        int created = tenantContext.runAs(companyId, generation::generateForCurrentCompany);
        int createdAgain = tenantContext.runAs(companyId, generation::generateForCurrentCompany);

        assertThat(created).isEqualTo(mondaysBetween(today, today.plusDays(offering.bookingRules().windowDays())) - 1);
        assertThat(createdAgain).isZero();
    }

    @Test
    void aDisabledOfferingGetsNoNewSlots() {
        Long companyId = data.newCompany();
        Offering offering = data.fixedPriceOffering(companyId);
        jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, route_id, capacity)"
                + " VALUES (?, ?, 1, '03:00', ?, 4)", companyId, offering.getId(), data.route(companyId, "Rojas a Capital"));
        jdbc.update("UPDATE offering SET status = 'DISABLED' WHERE id = ?", offering.getId());

        assertThat(tenantContext.<Integer>runAs(companyId, generation::generateForCurrentCompany)).isZero();
    }

    private static int mondaysBetween(LocalDate from, LocalDate to) {
        int count = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.MONDAY) {
                count++;
            }
        }
        return count;
    }
}
