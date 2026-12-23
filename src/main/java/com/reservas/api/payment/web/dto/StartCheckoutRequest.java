package com.reservas.api.payment.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The phone proves the booking is yours. It travels in the body, never in the URL.
 *
 * @param email where the payment provider sends the receipt; only needed if the booking has no email. It is not kept
 */
public record StartCheckoutRequest(
        @NotBlank(message = "El teléfono es obligatorio") @Size(max = 30) String phone,
        @Email(message = "El email no es válido") @Size(max = 254) String email) {
}
