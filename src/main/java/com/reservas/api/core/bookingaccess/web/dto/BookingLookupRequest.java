package com.reservas.api.core.bookingaccess.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookingLookupRequest(
        @NotBlank(message = "El código de reserva es obligatorio") @Size(max = 20) String code) {
}
