package com.reservas.api.payment.web.dto;

import com.reservas.api.payment.domain.PaymentStatus;

/** How the payment stands after asking for its refund: REFUNDED, or as it was if the provider is still on it. */
public record RefundResponse(PaymentStatus paymentStatus) {
}
