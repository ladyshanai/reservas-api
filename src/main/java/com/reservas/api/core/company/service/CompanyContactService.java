package com.reservas.api.core.company.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Contact data the admin publishes for customers. Always the company of the session, never one from the request. */
@Service
public class CompanyContactService {

    private final CompanyRepository companies;
    private final CurrentTenant tenant;
    private final PhoneFormat phones;

    public CompanyContactService(CompanyRepository companies, CurrentTenant tenant, PhoneFormat phones) {
        this.companies = companies;
        this.tenant = tenant;
        this.phones = phones;
    }

    @Transactional(readOnly = true)
    public Company current() {
        return companies.findById(tenant.companyId().orElseThrow()).orElseThrow();
    }

    /** Both are optional: a blank one stops being shown. */
    @Transactional
    public Company update(String whatsapp, String email) {
        Company company = current();
        company.changeContact(whatsapp == null || whatsapp.isBlank() ? null : phones.require(whatsapp), email);
        return company;
    }
}
