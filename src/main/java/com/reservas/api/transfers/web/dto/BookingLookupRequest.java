package com.reservas.api.transfers.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Code and phone travel in the body (never in the URL), so they do not end up in access logs. */
public record BookingLookupRequest(
        @NotBlank(message = "El código de reserva es obligatorio") @Size(max = 20) String code,
        @NotBlank(message = "El teléfono es obligatorio") @Size(max = 30) String phone) {
}
