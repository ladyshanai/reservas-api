package com.reservas.api.core.company.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.BrandColors;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Name and colors of a company. Always the current one, never one from the request. */
@Service
public class CompanyBrandService {

    private static final Logger log = LoggerFactory.getLogger(CompanyBrandService.class);

    private final CompanyRepository companies;
    private final CurrentTenant tenant;

    public CompanyBrandService(CompanyRepository companies, CurrentTenant tenant) {
        this.companies = companies;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public Company current() {
        return companies.findById(companyId()).orElseThrow();
    }

    @Transactional
    public Company update(String name, BrandColors colors, Long adminId) {
        Company company = lockCurrent();
        company.changeBrand(name, colors);
        log.info("Marca de la empresa {} cambiada por el usuario {}.", company.getId(), adminId);
        return company;
    }

    private Company lockCurrent() {
        return companies.findByIdForUpdate(companyId()).orElseThrow();
    }

    private Long companyId() {
        return tenant.companyId().orElseThrow();
    }
}
