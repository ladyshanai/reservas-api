package com.reservas.api.core.user.service;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.InvalidCredentialsException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/**
 * Checks phone and password within a company. The log says what happened with internal ids and the network, never
 * with the phone, the password or the mark of the browser.
 */
@Service
public class AuthenticationService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationService.class);

    private final CompanyRepository companies;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder passwordEncoder;
    private final LoginGuard guard;
    private final LoginDevices devices;
    /** Compared even when the user does not exist, so response time does not reveal it. */
    private final String dummyHash;

    public AuthenticationService(CompanyRepository companies, UserRepository users, TenantContext tenantContext,
                                 PasswordEncoder passwordEncoder, LoginGuard guard, LoginDevices devices) {
        this.companies = companies;
        this.users = users;
        this.tenantContext = tenantContext;
        this.passwordEncoder = passwordEncoder;
        this.guard = guard;
        this.devices = devices;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-constant-time");
    }

    public Login authenticate(String companySlug, String phone, String password, Origin origin) {
        String normalizedPhone = normalizeOrReject(phone);
        Long companyId = companies.findBySlugAndActiveTrue(companySlug).map(Company::getId).orElse(null);
        Optional<User> user = companyId == null ? Optional.empty()
                : tenantContext.runAs(companyId, () -> users.findByPhone(normalizedPhone));
        Long userId = user.map(User::getId).orElse(null);
        String deviceId = user.flatMap(found -> devices.recognize(origin.deviceMark(), found)).orElse(null);

        LoginGuard.Attempt attempt;
        try {
            attempt = guard.begin(companyId, normalizedPhone, origin.network(), deviceId);
        } catch (TooManyAttemptsException e) {
            log.warn("Ingreso bloqueado por intentos: empresa={}, usuario={}, red={}", companyId, userId,
                    origin.network());
            throw e;
        }

        boolean passwordMatches = passwordEncoder.matches(password, user.map(User::getPasswordHash).orElse(dummyHash));
        if (user.isEmpty() || !passwordMatches || !user.get().canLogIn()) {
            log.warn("Ingreso rechazado: empresa={}, usuario={}, red={}", companyId, userId, origin.network());
            throw new InvalidCredentialsException();
        }
        attempt.succeeded();
        log.info("Ingreso correcto: empresa={}, usuario={}, red={}, navegador conocido={}", companyId, userId,
                origin.network(), deviceId != null);
        User found = user.get();
        return new Login(new AuthenticatedUser(found.getId(), found.getCompanyId(), found.getName(),
                found.getRole().name()), devices.markFor(found));
    }

    private static String normalizeOrReject(String phone) {
        try {
            return PhoneNumber.normalize(phone);
        } catch (BusinessRuleException e) {
            throw new InvalidCredentialsException();
        }
    }

    /**
     * Where a login comes from.
     *
     * @param network    see ClientIp
     * @param deviceMark what this browser got the last time it logged in, or null
     */
    public record Origin(String network, @Nullable String deviceMark) {
    }

    /** @param deviceMark for the browser to keep (see LoginDevices) */
    public record Login(AuthenticatedUser user, String deviceMark) {
    }
}
