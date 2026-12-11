package com.reservas.api.core.slot.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Daily slot generation for every active company. One failing company does not stop the others. */
@Component
public class SlotGenerationJob {

    private static final Logger log = LoggerFactory.getLogger(SlotGenerationJob.class);

    private final CompanyRepository companies;
    private final TenantContext tenantContext;
    private final SlotGenerationService generation;

    public SlotGenerationJob(CompanyRepository companies, TenantContext tenantContext,
                             SlotGenerationService generation) {
        this.companies = companies;
        this.tenantContext = tenantContext;
        this.generation = generation;
    }

    @Scheduled(cron = "${app.slots.generation-cron}", zone = "${app.time-zone}")
    public void run() {
        for (Company company : companies.findByActiveTrue()) {
            try {
                int created = tenantContext.runAs(company.getId(), generation::generateForCurrentCompany);
                log.info("Salidas generadas para {}: {}", company.getSlug(), created);
            } catch (RuntimeException e) {
                log.error("Error generando salidas para {}", company.getSlug(), e);
            }
        }
    }
}
