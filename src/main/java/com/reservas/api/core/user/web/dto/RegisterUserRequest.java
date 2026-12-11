package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Customer sign-up. There is no role field: it is always created as CUSTOMER. */
public record RegisterUserRequest(
        @NotBlank(message = "La empresa es obligatoria") @Size(max = 60) String companySlug,
        @NotBlank(message = "El nombre es obligatorio") @Size(max = 120) String name,
        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "^[0-9 +()\\-]{8,30}$", message = "El teléfono no es válido") String phone,
        @Email(message = "El email no es válido") @Size(max = 254) String email,
        // BCrypt only uses the first 72 bytes: limited so the whole password counts.
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres") String password) {

    @Override
    public String toString() {
        return "RegisterUserRequest[companySlug=" + companySlug + ", phone=" + phone + "]";
    }
}
