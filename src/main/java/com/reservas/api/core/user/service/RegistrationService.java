package com.reservas.api.core.user.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** Creates admin accounts at startup. Customers have no account and nothing here is exposed through the API. */
@Service
public class RegistrationService {

    private static final String PHONE_TAKEN = "Ya existe una cuenta con ese teléfono.";

    private final CompanyRepository companies;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(CompanyRepository companies, UserRepository users, TenantContext tenantContext,
                               PasswordEncoder passwordEncoder) {
        this.companies = companies;
        this.users = users;
        this.tenantContext = tenantContext;
        this.passwordEncoder = passwordEncoder;
    }

    User registerAdmin(String companySlug, String name, String phone, String email, String password) {
        Long companyId = companies.getActiveBySlug(companySlug).getId();
        String normalizedPhone = PhoneNumber.normalize(phone);
        String cleanEmail = (email == null || email.isBlank()) ? null : email.trim();

        return tenantContext.runAs(companyId, () -> {
            if (users.findByPhone(normalizedPhone).isPresent()) {
                throw new ConflictException(PHONE_TAKEN);
            }
            try {
                return users.saveAndFlush(new User(name.trim(), normalizedPhone, cleanEmail,
                        passwordEncoder.encode(password), Role.ADMIN));
            } catch (DataIntegrityViolationException e) {
                // Two simultaneous registrations with the same phone: the database enforces uniqueness.
                throw new ConflictException(PHONE_TAKEN);
            }
        });
    }
}
