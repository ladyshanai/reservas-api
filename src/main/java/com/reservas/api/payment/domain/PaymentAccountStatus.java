package com.reservas.api.payment.domain;

public enum PaymentAccountStatus {
    CONNECTED,
    /** The provider no longer accepts its permissions: the company has to connect it again. */
    RECONNECT,
    /** Being disconnected: it takes no new payments while the open ones are closed. */
    CLOSING,
    DISCONNECTED
}
