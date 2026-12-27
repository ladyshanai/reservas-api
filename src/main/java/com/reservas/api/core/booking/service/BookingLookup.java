package com.reservas.api.core.booking.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptQuota;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.repository.BookingRepository;

/**
 * Finds a booking by its code alone. The code identifies it and is not a secret: use this only for answers that say
 * nothing about the customer. To show or change the booking, see BookingAccesses.
 * Codes that do not exist are limited per network, so they cannot be tried one by one. Do not call it inside a
 * transaction: a failure has to stay on record.
 */
@Component
public class BookingLookup {

    static final String NOT_FOUND = "No encontramos una reserva con ese código.";

    private final BookingRepository bookings;
    private final AttemptQuota attempts;
    private final CurrentTenant tenant;

    public BookingLookup(BookingRepository bookings,
                         @Qualifier(AttemptLimitConfig.BOOKING_LOOKUP) AttemptQuota attempts,
                         CurrentTenant tenant) {
        this.bookings = bookings;
        this.attempts = attempts;
        this.tenant = tenant;
    }

    /**
     * With its offering and slot loaded.
     *
     * @param network where the request comes from (see ClientIp)
     */
    public Booking find(String code, String network) {
        String key = tenant.companyId().orElseThrow() + "|" + network;
        if (!attempts.take(key)) {
            throw new TooManyAttemptsException();
        }
        Booking booking = BookingCode.normalize(code).flatMap(bookings::findByCode)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        // Only this attempt, never the failures before it: a valid code is no way to keep guessing others.
        attempts.giveBack(key);
        return booking;
    }
}
