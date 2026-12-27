package com.reservas.api.support;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.notification.domain.OutgoingMessage;
import com.reservas.api.notification.port.MessageDeliveryException;
import com.reservas.api.notification.port.MessageSender;

/**
 * Message provider for the tests: keeps every message instead of sending it, and can be told to fail.
 * Messages go out in the background, so the tests wait for them with {@link #next()}.
 */
@TestComponent
@Primary
public class RecordingMessageSender implements MessageSender {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private final BlockingQueue<OutgoingMessage> sent = new LinkedBlockingQueue<>();
    private final AtomicBoolean failNext = new AtomicBoolean();

    @Override
    public List<ContactChannel> channels() {
        return List.of(ContactChannel.WHATSAPP, ContactChannel.SMS);
    }

    @Override
    public void send(OutgoingMessage message) {
        if (failNext.getAndSet(false)) {
            throw new MessageDeliveryException("Proveedor caído (simulado en el test)");
        }
        sent.add(message);
    }

    /** The next message sent, waiting for it a few seconds. */
    public OutgoingMessage next() throws InterruptedException {
        OutgoingMessage message = sent.poll(WAIT.toMillis(), TimeUnit.MILLISECONDS);
        if (message == null) {
            throw new AssertionError("No se envió ningún mensaje");
        }
        return message;
    }

    /** Messages sent so far that no test took yet. */
    public List<OutgoingMessage> pending() {
        return List.copyOf(sent);
    }

    public void failNextSend() {
        failNext.set(true);
    }

    public void clear() {
        sent.clear();
        failNext.set(false);
    }
}
