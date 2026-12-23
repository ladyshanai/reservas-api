package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Ingresá tu contraseña actual")
        @Size(max = 72, message = "La contraseña es muy larga") String currentPassword,
        @NotBlank(message = "Ingresá la contraseña nueva")
        @Size(min = 10, message = "Usá al menos 10 caracteres")
        @Size(max = 72, message = "La contraseña es muy larga") String newPassword) {

    /** Keeps the passwords out of logs. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[]";
    }
}
