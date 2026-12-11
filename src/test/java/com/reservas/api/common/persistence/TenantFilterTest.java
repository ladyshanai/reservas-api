package com.reservas.api.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;

/** Checks that the automatic company filter is active on the data loaded by V2. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TenantFilterTest {

    private static final String CS_SLUG = "cs-viajes-y-comisiones";
    private static final long CS_SCHEDULES = 10;

    private final TenantContext tenantContext;
    private final CompanyRepository companies;
    private final OfferingScheduleRepository schedules;

    TenantFilterTest(TenantContext tenantContext,
                     CompanyRepository companies,
                     OfferingScheduleRepository schedules) {
        this.tenantContext = tenantContext;
        this.companies = companies;
        this.schedules = schedules;
    }

    @AfterEach
    void clearContext() {
        tenantContext.clear();
    }

    @Test
    void withTheCompanyInContextItsSchedulesAreVisible() {
        Long csId = companies.getActiveBySlug(CS_SLUG).getId();

        long count = tenantContext.runAs(csId, schedules::count);

        assertThat(count).isEqualTo(CS_SCHEDULES);
    }

    @Test
    void withoutACompanyInContextNothingIsVisible() {
        assertThat(schedules.count()).isZero();
    }

    @Test
    void withAnotherCompanyInContextCsSchedulesAreNotVisible() {
        long count = tenantContext.runAs(999_999L, schedules::count);

        assertThat(count).isZero();
    }
}
