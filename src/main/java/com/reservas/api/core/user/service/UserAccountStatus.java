package com.reservas.api.core.user.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.reservas.api.common.security.AccountStatus;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.user.repository.UserRepository;

@Component
class UserAccountStatus implements AccountStatus {

    private final UserRepository users;
    private final TenantContext tenantContext;

    UserAccountStatus(UserRepository users, TenantContext tenantContext) {
        this.users = users;
        this.tenantContext = tenantContext;
    }

    @Override
    public Optional<Account> current(AuthenticatedUser user) {
        return tenantContext.runAs(user.companyId(), () -> users.findActiveAccount(user.userId()))
                .map(found -> new Account(new AuthenticatedUser(user.userId(), user.companyId(), found.name(),
                        found.role().name()), found.companySlug()));
    }
}
