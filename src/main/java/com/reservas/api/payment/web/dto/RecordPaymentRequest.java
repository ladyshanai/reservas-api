package com.reservas.api.payment.web.dto;

import com.reservas.api.payment.domain.ManualPaymentMethod;

import jakarta.validation.constraints.NotNull;

/** There is no amount: a booking is always collected whole, at the price it was made. */
public record RecordPaymentRequest(
        @NotNull(message = "Elegí cómo pagó el cliente") ManualPaymentMethod method) {
}
