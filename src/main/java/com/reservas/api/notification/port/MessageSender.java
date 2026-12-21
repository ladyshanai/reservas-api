package com.reservas.api.notification.port;

import com.reservas.api.notification.domain.OutgoingMessage;

/**
 * Port to the WhatsApp / SMS provider. The app only knows this interface: the simulated adapter is used
 * until a real provider is integrated (chosen with {@code app.notifications.provider}).
 */
public interface MessageSender {

    /**
     * Delivers the message or throws {@link MessageDeliveryException}. Implementations must not log
     * the text or the full phone number.
     */
    void send(OutgoingMessage message);
}
