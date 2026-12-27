package com.reservas.api.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.payment.service.PaymentService;

/** The unpaid bookings of one company expire even if another one fails. */
class PaymentExpiryJobTest {

    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final TenantContext tenantContext = new TenantContext();

    @Test
    void aCompanyThatFailsDoesNotStopTheOthers() {
        Company failing = company(1L);
        Company working = company(2L);
        when(companies.findAll()).thenReturn(List.of(failing, working));
        when(payments.overdueBookingIds()).thenAnswer(call -> {
            if (tenantContext.companyId().orElseThrow() == 1L) {
                throw new IllegalStateException("Test");
            }
            return List.of(20L);
        });
        List<Long> expired = new ArrayList<>();
        when(payments.expireIfOverdue(any())).thenAnswer(call -> expired.add(call.getArgument(0)));

        new PaymentExpiryJob(companies, tenantContext, payments).run();

        assertThat(expired).containsExactly(20L);
        assertThat(tenantContext.companyId()).isEmpty();
    }

    private static Company company(Long id) {
        Company company = mock(Company.class);
        when(company.getId()).thenReturn(id);
        return company;
    }
}
