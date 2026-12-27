package com.reservas.api.notification.adapter;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.notification.domain.OutgoingMessage;
import com.reservas.api.notification.port.MessageDeliveryException;
import com.reservas.api.notification.port.MessageSender;

/** The platform works without automatic messages: customers keep their code from the screen or the receipt. */
@Component
@ConditionalOnProperty(name = "app.notifications.provider", havingValue = "none")
public class NoMessageSender implements MessageSender {

    @Override
    public List<ContactChannel> channels() {
        return List.of();
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public void send(OutgoingMessage message) {
        throw new MessageDeliveryException("No hay un proveedor de mensajes configurado.");
    }
}
