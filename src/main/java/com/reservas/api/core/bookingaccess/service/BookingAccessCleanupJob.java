package com.reservas.api.core.bookingaccess.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Every night, for every company, suspended ones included: what already ended is not kept. */
@Component
public class BookingAccessCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(BookingAccessCleanupJob.class);

    private final CompanyRepository companies;
    private final TenantContext tenantContext;
    private final BookingAccessCleanup cleanup;

    public BookingAccessCleanupJob(CompanyRepository companies, TenantContext tenantContext,
                                   BookingAccessCleanup cleanup) {
        this.companies = companies;
        this.tenantContext = tenantContext;
        this.cleanup = cleanup;
    }

    @Scheduled(cron = "${app.booking-access.cleanup-cron}", zone = "${app.time-zone}")
    public void run() {
        for (Company company : companies.findAll()) {
            try {
                int deleted = tenantContext.runAs(company.getId(), cleanup::deleteEnded);
                if (deleted > 0) {
                    log.info("Accesos a reservas vencidos en {}: {}", company.getSlug(), deleted);
                }
            } catch (RuntimeException e) {
                log.warn("No se pudieron borrar los accesos vencidos de {}: {}", company.getSlug(), e.getMessage());
            }
        }
    }
}
