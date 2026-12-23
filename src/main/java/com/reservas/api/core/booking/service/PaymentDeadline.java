package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * How long a new fixed-price booking holds its place while the customer pays. A booking made by the
 * company (by phone, WhatsApp or in person) waits longer: the customer is not in front of the payment page.
 */
@Component
public class PaymentDeadline {

    private final Clock clock;
    private final Duration holdTime;
    private final Duration manualHoldTime;

    public PaymentDeadline(Clock clock, @Value("${app.payments.pending-minutes}") long pendingMinutes,
                           @Value("${app.payments.manual-pending-hours}") long manualPendingHours) {
        if (pendingMinutes <= 0) {
            throw new IllegalStateException("app.payments.pending-minutes debe ser mayor a cero");
        }
        if (manualPendingHours <= 0) {
            throw new IllegalStateException("app.payments.manual-pending-hours debe ser mayor a cero");
        }
        this.clock = clock;
        this.holdTime = Duration.ofMinutes(pendingMinutes);
        this.manualHoldTime = Duration.ofHours(manualPendingHours);
    }

    /** Deadline for a booking the customer makes now. */
    public Instant fromNow() {
        return clock.instant().plus(holdTime);
    }

    /** Deadline for a booking the company makes now. It never goes past the departure. */
    public Instant forManualBooking(LocalDateTime departure) {
        Instant due = clock.instant().plus(manualHoldTime);
        Instant departs = departure.atZone(clock.getZone()).toInstant();
        return departs.isBefore(due) ? departs : due;
    }
}
