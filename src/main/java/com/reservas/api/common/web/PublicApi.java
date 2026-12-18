package com.reservas.api.common.web;

/**
 * Base path of the public layer: what customers use without an account.
 * The company comes from {slug} (resolved by PublicCompanyTenantInterceptor), never from a session.
 */
public final class PublicApi {

    public static final String BASE = "/api/v1/public/companies/{slug}";

    private PublicApi() {
    }
}
