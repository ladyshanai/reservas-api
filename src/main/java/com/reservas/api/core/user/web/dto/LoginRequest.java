package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "La empresa es obligatoria") @Size(max = 60) String companySlug,
        @NotBlank(message = "El teléfono es obligatorio") @Size(max = 30) String phone,
        @NotBlank(message = "La contraseña es obligatoria") @Size(max = 72) String password) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "LoginRequest[companySlug=" + companySlug + ", phone=" + phone + "]";
    }
}
