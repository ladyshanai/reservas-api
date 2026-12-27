package com.reservas.api.core.user.web.dto;

import jakarta.validation.constraints.Size;

public record NewLinkRequest(@Size(max = 72, message = "La contraseña es muy larga") String currentPassword) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "NewLinkRequest[]";
    }
}
