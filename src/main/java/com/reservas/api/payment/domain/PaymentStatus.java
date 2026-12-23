package com.reservas.api.payment.domain;

public enum PaymentStatus {
    /** Checkout started, no answer from the provider yet. */
    PENDING,
    APPROVED,
    /** The booking expired before the payment was approved. */
    EXPIRED,
    /** Approved when the booking could no longer be confirmed (expired or cancelled): the money goes back. */
    TO_REFUND,
    REFUNDED,
    /** The customer disowned the charge at their bank. It is settled at the provider. */
    DISPUTED
}
