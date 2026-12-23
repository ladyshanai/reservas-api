package com.reservas.api.core.user.service;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptLimiter;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** An admin changes their own password, proving they know the current one. */
@Service
public class PasswordService {

    /** BCrypt takes up to 72 bytes; an accent or an emoji takes more than one. */
    private static final int MAX_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AttemptLimiter attemptLimiter;

    public PasswordService(UserRepository users, PasswordEncoder passwordEncoder,
                           @Qualifier(AttemptLimitConfig.LOGIN) AttemptLimiter attemptLimiter) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.attemptLimiter = attemptLimiter;
    }

    /** The current password has the same limit of attempts as the login: an open session is no way to guess it. */
    @Transactional
    public void change(Long userId, String currentPassword, String newPassword) {
        String attemptKey = "password-change|" + userId;
        if (attemptLimiter.isBlocked(attemptKey)) {
            throw new TooManyAttemptsException();
        }
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("El usuario no existe."));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            attemptLimiter.recordFailure(attemptKey);
            throw new InvalidFieldException("currentPassword", "La contraseña actual no es correcta.");
        }
        attemptLimiter.recordSuccess(attemptKey);
        if (currentPassword.equals(newPassword)) {
            throw new InvalidFieldException("newPassword", "La contraseña nueva tiene que ser distinta de la actual.");
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidFieldException("newPassword", "La contraseña es muy larga");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
    }
}
