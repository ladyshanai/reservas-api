package com.reservas.api.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/**
 * Renews the permissions of the payment accounts long before they expire, for every company, suspended ones included.
 * It has a month of daily attempts, so a provider that is down for a while does no harm.
 */
@Component
public class PaymentAccountRenewalJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentAccountRenewalJob.class);
    private static final Duration AHEAD = Duration.ofDays(30);

    private final CompanyRepository companies;
    private final TenantContext tenantContext;
    private final PaymentAccounts accounts;
    private final Clock clock;

    public PaymentAccountRenewalJob(CompanyRepository companies, TenantContext tenantContext, PaymentAccounts accounts,
                                    Clock clock) {
        this.companies = companies;
        this.tenantContext = tenantContext;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.payments.account-renewal-cron}", zone = "${app.time-zone}")
    public void run() {
        Instant limit = clock.instant().plus(AHEAD);
        for (Company company : companies.findAll()) {
            try {
                tenantContext.runAs(company.getId(), () -> {
                    accounts.renewIfExpiringBefore(limit);
                    return null;
                });
            } catch (RuntimeException e) {
                log.warn("No se renovaron los permisos de cobro de {}: {}", company.getSlug(), e.getMessage());
            }
        }
    }
}
