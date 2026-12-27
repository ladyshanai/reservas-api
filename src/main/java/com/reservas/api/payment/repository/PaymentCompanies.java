package com.reservas.api.payment.repository;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Which company a payment belongs to, for the notices of the provider, which do not say it. The only query about
 * payments that looks at every company, and it returns nothing but the id.
 */
@Repository
public class PaymentCompanies {

    private final JdbcClient jdbc;

    public PaymentCompanies(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> companyOf(String provider, String externalId) {
        return jdbc.sql("SELECT company_id FROM payment WHERE provider = ? AND external_id = ?")
                .param(provider).param(externalId).query(Long.class).optional();
    }
}
