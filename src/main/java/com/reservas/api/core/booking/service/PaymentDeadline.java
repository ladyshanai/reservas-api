package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** How long a new fixed-price booking holds its place while the customer pays. */
@Component
public class PaymentDeadline {

    private final Clock clock;
    private final Duration holdTime;

    public PaymentDeadline(Clock clock, @Value("${app.payments.pending-minutes}") long pendingMinutes) {
        if (pendingMinutes <= 0) {
            throw new IllegalStateException("app.payments.pending-minutes debe ser mayor a cero");
        }
        this.clock = clock;
        this.holdTime = Duration.ofMinutes(pendingMinutes);
    }

    /** Deadline for a booking made now. */
    public Instant fromNow() {
        return clock.instant().plus(holdTime);
    }
}
