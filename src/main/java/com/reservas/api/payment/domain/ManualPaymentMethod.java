package com.reservas.api.payment.domain;

/** How a customer paid the company directly, outside the online payment. Stored as the payment's provider. */
public enum ManualPaymentMethod {
    CASH,
    TRANSFER
}
