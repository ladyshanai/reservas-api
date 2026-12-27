package com.reservas.api.payment.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What the provider answered, as the browser brought it back. */
public record AuthorizationRequest(@NotBlank(message = "Falta el código") @Size(max = 300, message = "Código inválido") String code,
                                   @NotBlank(message = "Falta el estado") @Size(max = 300, message = "Estado inválido") String state) {

    /** Keeps both out of logs. */
    @Override
    public String toString() {
        return "AuthorizationRequest[]";
    }
}
