package com.reservas.api.core.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** An admin changes their own password, proving they know the current one. */
@Service
public class PasswordService {

    private static final Logger log = LoggerFactory.getLogger(PasswordService.class);

    private final UserRepository users;
    private final NewPassword newPasswords;
    private final CurrentPassword current;
    private final TransactionOperations transaction;

    public PasswordService(UserRepository users, NewPassword newPasswords, CurrentPassword current,
                           TransactionOperations transaction) {
        this.users = users;
        this.newPasswords = newPasswords;
        this.current = current;
        this.transaction = transaction;
    }

    public void change(Long userId, String currentPassword, String newPassword) {
        current.require(userId, currentPassword);
        if (currentPassword.equals(newPassword)) {
            throw new InvalidFieldException("newPassword", "La contraseña nueva tiene que ser distinta de la actual.");
        }
        String newHash = newPasswords.hash(newPassword);
        transaction.executeWithoutResult(status -> userOf(userId).changePassword(newHash));
        log.info("Contraseña cambiada: usuario={}", userId);
    }

    private User userOf(Long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("El usuario no existe."));
    }
}
