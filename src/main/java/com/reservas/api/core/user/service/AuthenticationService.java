package com.reservas.api.core.user.service;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.InvalidCredentialsException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptLimiter;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** Checks phone and password within a company. */
@Service
public class AuthenticationService {

    private final CompanyRepository companies;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder passwordEncoder;
    private final AttemptLimiter attemptLimiter;
    /** Compared even when the user does not exist, so response time does not reveal it. */
    private final String dummyHash;

    public AuthenticationService(CompanyRepository companies, UserRepository users, TenantContext tenantContext,
                                 PasswordEncoder passwordEncoder,
                                 @Qualifier(AttemptLimitConfig.LOGIN) AttemptLimiter attemptLimiter) {
        this.companies = companies;
        this.users = users;
        this.tenantContext = tenantContext;
        this.passwordEncoder = passwordEncoder;
        this.attemptLimiter = attemptLimiter;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-constant-time");
    }

    public AuthenticatedUser authenticate(String companySlug, String phone, String password) {
        String normalizedPhone = normalizeOrReject(phone);
        String attemptKey = companySlug + "|" + normalizedPhone;
        if (attemptLimiter.isBlocked(attemptKey)) {
            throw new TooManyAttemptsException();
        }

        Optional<User> user = companies.findBySlugAndActiveTrue(companySlug)
                .flatMap(company -> tenantContext.runAs(company.getId(), () -> users.findByPhone(normalizedPhone)));
        boolean passwordMatches = passwordEncoder.matches(password, user.map(User::getPasswordHash).orElse(dummyHash));

        if (user.isEmpty() || !passwordMatches || !user.get().isActive()) {
            attemptLimiter.recordFailure(attemptKey);
            throw new InvalidCredentialsException();
        }
        attemptLimiter.recordSuccess(attemptKey);
        User found = user.get();
        return new AuthenticatedUser(found.getId(), found.getCompanyId(), found.getName(), found.getRole().name());
    }

    private static String normalizeOrReject(String phone) {
        try {
            return PhoneNumber.normalize(phone);
        } catch (BusinessRuleException e) {
            throw new InvalidCredentialsException();
        }
    }
}
