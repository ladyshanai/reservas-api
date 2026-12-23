package com.reservas.api.core.company.web.dto;

import com.reservas.api.core.company.domain.Company;

/** Null = not published. */
public record CompanyContactResponse(String whatsapp, String email) {

    public static CompanyContactResponse from(Company company) {
        return new CompanyContactResponse(company.getWhatsapp(), company.getEmail());
    }
}
