package com.reservas.api.payment.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The phone proves the booking is yours. It travels in the body, never in the URL. */
public record StartCheckoutRequest(
        @NotBlank(message = "El teléfono es obligatorio") @Size(max = 30) String phone) {
}
