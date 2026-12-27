package com.reservas.api.core.company.web;

import org.springframework.lang.Nullable;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.domain.CompanyImage;

/**
 * Address of the images of a company, in this same site. It changes with each image, so browsers can keep them.
 * Null if it has none.
 */
public final class CompanyImageUrl {

    static final String LOGO = PublicApi.BASE + "/logo";
    static final String COVER = PublicApi.BASE + "/cover";

    private CompanyImageUrl() {
    }

    public static @Nullable String logoOf(Company company) {
        return of(company, CompanyImage.LOGO, LOGO);
    }

    public static @Nullable String coverOf(Company company) {
        return of(company, CompanyImage.COVER, COVER);
    }

    private static @Nullable String of(Company company, CompanyImage kind, String path) {
        String key = company.imageKey(kind);
        return key == null ? null : path.replace("{slug}", company.getSlug()) + "?v=" + key;
    }
}
