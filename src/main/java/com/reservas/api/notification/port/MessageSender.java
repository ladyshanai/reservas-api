package com.reservas.api.notification.port;

import java.util.List;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.notification.domain.OutgoingMessage;

/**
 * Port to the WhatsApp / SMS provider. The app only knows this interface; the adapter is chosen with
 * {@code app.notifications.provider}: "none" or, in development, "simulated", until a real one is integrated.
 */
public interface MessageSender {

    /**
     * Channels by which a message really reaches the customer, in the order to offer them. Empty when none does:
     * then nobody may be told that a message was sent.
     */
    List<ContactChannel> channels();

    /** False when there is nothing to hand messages to, so none should be prepared. */
    default boolean isEnabled() {
        return true;
    }

    /**
     * Delivers the message or throws {@link MessageDeliveryException}. Implementations must not log
     * the text or the full phone number.
     */
    void send(OutgoingMessage message);
}
