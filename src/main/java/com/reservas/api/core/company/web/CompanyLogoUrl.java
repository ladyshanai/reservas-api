package com.reservas.api.core.company.web;

import org.springframework.lang.Nullable;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.company.domain.Company;

/** Address of the logo of a company, in this same site. It changes with each logo, so browsers can keep the image. */
public final class CompanyLogoUrl {

    static final String PATH = PublicApi.BASE + "/logo";

    private CompanyLogoUrl() {
    }

    /** Null if it has none. */
    public static @Nullable String of(Company company) {
        return company.getLogoKey() == null ? null
                : PATH.replace("{slug}", company.getSlug()) + "?v=" + company.getLogoKey();
    }
}
