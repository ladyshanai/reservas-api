package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import org.springframework.stereotype.Component;

import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.CompanyBookingRules;

/**
 * How long a new fixed-price booking holds its place while the customer pays. One paid by transfer or in cash, or made
 * by the company (by phone, WhatsApp or in person), waits longer: the customer is not in front of the payment page.
 */
@Component
public class PaymentDeadline {

    private final Clock clock;
    private final CompanyBookingRules rules;

    public PaymentDeadline(Clock clock, CompanyBookingRules rules) {
        this.clock = clock;
        this.rules = rules;
    }

    /** Deadline for a booking the customer makes now, depending on how they chose to pay. */
    public Instant forCustomer(PaymentMethod method, LocalDateTime departure) {
        return method.isDirect() ? forDirectPayment(departure)
                : clock.instant().plus(Duration.ofMinutes(rules.current().paymentMinutes()));
    }

    /**
     * Deadline to pay the company directly, or for a booking the company makes now. It never goes past the departure.
     */
    public Instant forDirectPayment(LocalDateTime departure) {
        Instant due = clock.instant().plus(Duration.ofHours(rules.current().manualPaymentHours()));
        Instant departs = departure.atZone(clock.getZone()).toInstant();
        return departs.isBefore(due) ? departs : due;
    }
}
