package com.reservas.api.core.booking.domain;

/** Where the customer wants to receive their booking code. */
public enum ContactChannel {
    WHATSAPP,
    SMS;

    /** WhatsApp unless the customer chose otherwise. */
    public static ContactChannel orDefault(ContactChannel chosen) {
        return chosen != null ? chosen : WHATSAPP;
    }
}
