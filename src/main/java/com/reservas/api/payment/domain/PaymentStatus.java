package com.reservas.api.payment.domain;

public enum PaymentStatus {
    /** Checkout started, no answer from the provider yet. */
    PENDING,
    APPROVED,
    /** The booking expired before the payment was approved. */
    EXPIRED
}
