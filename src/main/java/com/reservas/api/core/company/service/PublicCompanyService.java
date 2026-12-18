package com.reservas.api.core.company.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.offering.service.OfferingCatalogReader;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogOffering;

/**
 * Public face of a company for visitors without a session: brand and catalog, no personal data.
 * The request already runs as the company of the URL (PublicCompanyTenantInterceptor),
 * so data of another company can never show up.
 */
@Service
public class PublicCompanyService {

    private final CompanyRepository companies;
    private final OfferingCatalogReader catalog;
    private final CurrentTenant tenant;

    public PublicCompanyService(CompanyRepository companies, OfferingCatalogReader catalog, CurrentTenant tenant) {
        this.companies = companies;
        this.catalog = catalog;
        this.tenant = tenant;
    }

    public PublicCompany current() {
        Company company = companies.findById(tenant.companyId().orElseThrow()).orElseThrow();
        return new PublicCompany(company, catalog.read());
    }

    public record PublicCompany(Company company, List<CatalogOffering> offerings) {
    }
}
