package com.reservas.api.core.bookingaccess.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** In the body, never in the URL, so it does not end up in access logs. */
public record RedeemAccessCodeRequest(
        @NotBlank(message = "El código de acceso es obligatorio") @Size(max = 20) String accessCode) {
}
