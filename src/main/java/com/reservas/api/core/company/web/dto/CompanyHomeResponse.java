package com.reservas.api.core.company.web.dto;

import org.springframework.lang.Nullable;

import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.web.CompanyImageUrl;

/** What the company loaded for its home page. Null = the website uses its general text, or no image. */
public record CompanyHomeResponse(@Nullable String tagline, @Nullable String terms, @Nullable String coverUrl) {

    public static CompanyHomeResponse from(Company company) {
        return new CompanyHomeResponse(company.getTagline(), company.getTerms(), CompanyImageUrl.coverOf(company));
    }
}
