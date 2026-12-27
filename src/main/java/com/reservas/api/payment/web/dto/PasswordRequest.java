package com.reservas.api.payment.web.dto;

import jakarta.validation.constraints.Size;

/** The password of the admin, checked by the service. */
public record PasswordRequest(@Size(max = 72, message = "La contraseña no es válida") String currentPassword) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "PasswordRequest[]";
    }
}
