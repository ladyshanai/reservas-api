package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** In the body, not in the address, so it does not end up in the logs of any server. */
public record AccountLinkRequest(@NotBlank(message = "Falta la clave del enlace") @Size(max = 100) String key) {

    @Override
    public String toString() {
        return "AccountLinkRequest[]";
    }
}
