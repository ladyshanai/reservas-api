package com.reservas.api.notification.domain;

import java.util.Objects;

import com.reservas.api.core.booking.domain.ContactChannel;

/** A text message ready to be delivered by WhatsApp or SMS. */
public record OutgoingMessage(ContactChannel channel, InternationalPhone to, String text) {

    public OutgoingMessage {
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(text, "text");
    }

    /** Never prints the text: it may hold a booking code. */
    @Override
    public String toString() {
        return "OutgoingMessage[channel=" + channel + ", to=" + to.masked() + "]";
    }
}
