package com.reservas.api.core.company.service;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.offering.service.OfferingCatalogReader;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogOffering;

/**
 * Public face of a company for visitors without a session: brand and catalog, no personal data.
 * Everything is read as that company, so data of another company can never show up.
 */
@Service
public class PublicCompanyService {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9-]{1,60}$");
    private static final String NOT_FOUND = "La empresa indicada no existe o no está activa.";

    private final CompanyRepository companies;
    private final OfferingCatalogReader catalog;
    private final TenantContext tenantContext;

    public PublicCompanyService(CompanyRepository companies, OfferingCatalogReader catalog,
                                TenantContext tenantContext) {
        this.companies = companies;
        this.catalog = catalog;
        this.tenantContext = tenantContext;
    }

    public PublicCompany get(String slug) {
        if (slug == null || !SLUG.matcher(slug).matches()) {
            throw new NotFoundException(NOT_FOUND);
        }
        Company company = companies.getActiveBySlug(slug);
        // The catalog reader opens its own transaction inside runAs, so Hibernate filters by this company.
        List<CatalogOffering> offerings = tenantContext.runAs(company.getId(), catalog::read);
        return new PublicCompany(company, offerings);
    }

    public record PublicCompany(Company company, List<CatalogOffering> offerings) {
    }
}
