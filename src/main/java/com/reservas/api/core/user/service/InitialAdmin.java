package com.reservas.api.core.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.repository.UserRepository;

/**
 * On startup, creates a company administrator if configured and none exists yet.
 * Never modifies an existing admin and never logs the password.
 */
@Component
@EnableConfigurationProperties(InitialAdminProperties.class)
public class InitialAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdmin.class);

    private final InitialAdminProperties properties;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final RegistrationService registration;

    public InitialAdmin(InitialAdminProperties properties, CompanyRepository companies, UserRepository users,
                        TenantContext tenantContext, RegistrationService registration) {
        this.properties = properties;
        this.companies = companies;
        this.users = users;
        this.tenantContext = tenantContext;
        this.registration = registration;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isComplete()) {
            log.info("Administrador inicial no configurado: se omite.");
            return;
        }
        Long companyId = companies.getActiveBySlug(properties.companySlug()).getId();
        if (tenantContext.runAs(companyId, () -> users.existsByRole(Role.ADMIN))) {
            log.info("La empresa {} ya tiene administrador: no se crea otro.", properties.companySlug());
            return;
        }
        registration.register(properties.companySlug(), properties.nameOrDefault(), properties.phone(), null,
                properties.password(), Role.ADMIN);
        log.info("Administrador inicial creado para la empresa {}.", properties.companySlug());
    }
}
