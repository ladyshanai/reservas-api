package com.reservas.api.notification.port;

/** The provider could not deliver a message. Never shown to the customer: the booking is already made. */
public class MessageDeliveryException extends RuntimeException {

    public MessageDeliveryException(String message) {
        super(message);
    }

    public MessageDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
