package com.reservas.api.payment.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** @param email where the payment provider sends the receipt; only needed if the booking has no email. It is not kept */
public record StartCheckoutRequest(
        @Email(message = "El email no es válido") @Size(max = 254) String email) {
}
