package com.reservas.api.notification.adapter;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.notification.domain.OutgoingMessage;
import com.reservas.api.notification.port.MessageSender;

/**
 * Test provider: nothing is sent, the message is only written to the log (masked phone, without the text,
 * which holds the booking code). It offers no channel, because no customer receives anything.
 */
@Component
@ConditionalOnProperty(name = "app.notifications.provider", havingValue = "simulated")
public class SimulatedMessageSender implements MessageSender {

    private static final Logger log = LoggerFactory.getLogger(SimulatedMessageSender.class);

    @Override
    public List<ContactChannel> channels() {
        return List.of();
    }

    @Override
    public void send(OutgoingMessage message) {
        log.info("Mensaje SIMULADO por {} a {} ({} caracteres): no se envió nada.",
                message.channel(), message.to().masked(), message.text().length());
    }
}
