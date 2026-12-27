package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChoosePasswordRequest(
        @NotBlank(message = "Falta la clave del enlace") @Size(max = 100) String key,
        @NotBlank(message = "Ingresá la contraseña nueva")
        @Size(min = 10, message = "Usá al menos 10 caracteres")
        @Size(max = 72, message = "La contraseña es muy larga") String newPassword) {

    /** Keeps the key and the password out of logs. */
    @Override
    public String toString() {
        return "ChoosePasswordRequest[]";
    }
}
