package com.reservas.api.core.user.service;

import java.nio.charset.StandardCharsets;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.InvalidFieldException;

/** Hashes a password someone just chose. Its minimum length is validated in the request. */
@Component
class NewPassword {

    /** BCrypt takes up to 72 bytes; an accent or an emoji takes more than one. */
    private static final int MAX_BYTES = 72;

    private final PasswordEncoder encoder;

    NewPassword(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    String hash(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidFieldException("newPassword", "La contraseña es muy larga");
        }
        return encoder.encode(password);
    }
}
