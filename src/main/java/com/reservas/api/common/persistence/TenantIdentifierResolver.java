package com.reservas.api.common.persistence;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

import com.reservas.api.common.tenant.CurrentTenant;

/**
 * Tells Hibernate which company is current.
 * Fails closed: with no company in context it returns an id that does not exist,
 * so queries come back empty instead of returning data of every company.
 */
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<Long> {

    /** No company can have this id (identities start at 1). */
    static final Long NO_TENANT = -1L;

    private final CurrentTenant currentTenant;

    public TenantIdentifierResolver(CurrentTenant currentTenant) {
        this.currentTenant = currentTenant;
    }

    @Override
    public Long resolveCurrentTenantIdentifier() {
        return currentTenant.companyId().orElse(NO_TENANT);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }
}
