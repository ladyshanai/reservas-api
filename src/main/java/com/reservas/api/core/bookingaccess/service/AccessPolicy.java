package com.reservas.api.core.bookingaccess.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.domain.Booking;

/**
 * How long accesses and access codes last (app.booking-access). Each booking has its own end, counted from the day
 * of its trip, although the same browser may hold several.
 */
@Component
public class AccessPolicy {

    private final Clock clock;
    private final int daysAfterTrip;
    private final Duration ownCodeLife;
    private final Duration companyCodeLife;

    public AccessPolicy(Clock clock,
                        @Value("${app.booking-access.days-after-trip}") int daysAfterTrip,
                        @Value("${app.booking-access.own-code-minutes}") long ownCodeMinutes,
                        @Value("${app.booking-access.company-code-minutes}") long companyCodeMinutes) {
        this.clock = clock;
        this.daysAfterTrip = daysAfterTrip;
        this.ownCodeLife = Duration.ofMinutes(ownCodeMinutes);
        this.companyCodeLife = Duration.ofMinutes(companyCodeMinutes);
    }

    /** Trips before this day can no longer be managed without an account. */
    LocalDate firstOpenTripDay() {
        return LocalDate.now(clock).minusDays(daysAfterTrip);
    }

    boolean isOpen(Booking booking) {
        return !booking.getDate().isBefore(firstOpenTripDay());
    }

    /** The customer reads it on one screen and types it on another. */
    Duration ownCodeLife() {
        return ownCodeLife;
    }

    /** The company dictates it by phone. */
    Duration companyCodeLife() {
        return companyCodeLife;
    }
}
