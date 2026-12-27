package com.reservas.api.core.company.web.dto;

import org.springframework.lang.Nullable;

import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.web.CompanyImageUrl;

/** Brand of the company, as the panel edits it. What is null was never set. */
public record CompanyProfileResponse(String name, @Nullable String primaryColor, @Nullable String secondaryColor,
                                     @Nullable String logoUrl) {

    public static CompanyProfileResponse from(Company company) {
        return new CompanyProfileResponse(company.getName(), company.getPrimaryColor(), company.getSecondaryColor(),
                CompanyImageUrl.logoOf(company));
    }
}
