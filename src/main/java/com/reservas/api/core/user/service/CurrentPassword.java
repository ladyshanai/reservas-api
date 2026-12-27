package com.reservas.api.core.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptQuota;
import com.reservas.api.core.user.repository.UserRepository;

/**
 * An admin proves they know their password before a delicate change: an open session is not enough, nor a way to guess
 * it. The attempts are limited, and counted outside any transaction so a failure stays on record.
 */
@Component
public class CurrentPassword {

    private static final Logger log = LoggerFactory.getLogger(CurrentPassword.class);
    private static final String FIELD = "currentPassword";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AttemptQuota attempts;

    public CurrentPassword(UserRepository users, PasswordEncoder passwordEncoder,
                           @Qualifier(AttemptLimitConfig.PASSWORD_CHANGE) AttemptQuota attempts) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.attempts = attempts;
    }

    public void require(Long userId, @Nullable String password) {
        if (password == null || password.isBlank()) {
            throw new InvalidFieldException(FIELD, "Ingresá tu contraseña actual");
        }
        String key = userId.toString();
        if (!attempts.take(key)) {
            log.warn("Contraseña actual bloqueada por intentos: usuario={}", userId);
            throw new TooManyAttemptsException();
        }
        String hash = users.findById(userId).orElseThrow(() -> new NotFoundException("El usuario no existe."))
                .getPasswordHash();
        if (!passwordEncoder.matches(password, hash)) {
            log.warn("Contraseña actual rechazada: usuario={}", userId);
            throw new InvalidFieldException(FIELD, "La contraseña actual no es correcta.");
        }
        attempts.reset(key);
    }
}
