package com.reservas.api.core.company.domain;

/** How a customer can pay a fixed-price booking, in the order they are offered. */
public enum PaymentMethod {
    /** Through the payment provider: its answer confirms the booking. */
    ONLINE,
    /** To the account of the company, which confirms the booking when it records the payment. */
    TRANSFER,
    /** To the company, which confirms the booking when it records the payment. */
    CASH;

    /** The company collects it itself, so it takes longer than paying online. */
    public boolean isDirect() {
        return this != ONLINE;
    }
}
