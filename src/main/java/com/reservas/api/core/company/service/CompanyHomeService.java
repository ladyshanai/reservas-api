package com.reservas.api.core.company.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** What the current company writes for the home page of its website. Its image is in CompanyImages. */
@Service
public class CompanyHomeService {

    private static final Logger log = LoggerFactory.getLogger(CompanyHomeService.class);

    private final CompanyRepository companies;
    private final CurrentTenant tenant;

    public CompanyHomeService(CompanyRepository companies, CurrentTenant tenant) {
        this.companies = companies;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public Company current() {
        return companies.findById(companyId()).orElseThrow();
    }

    /** Both are optional: without one, the website uses its general text. */
    @Transactional
    public Company update(@Nullable String tagline, @Nullable String terms, Long adminId) {
        Company company = companies.findByIdForUpdate(companyId()).orElseThrow();
        company.changeHome(tagline, terms);
        log.info("Textos de la portada de la empresa {} cambiados por el usuario {}.", company.getId(), adminId);
        return company;
    }

    private Long companyId() {
        return tenant.companyId().orElseThrow();
    }
}
