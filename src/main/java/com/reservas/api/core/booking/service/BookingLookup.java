package com.reservas.api.core.booking.service;

import java.util.Optional;
import java.util.function.Predicate;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptLimiter;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.repository.BookingRepository;

/**
 * Finds a booking by its code and the customer's phone: both must match.
 * The phone may be written in any usual way (see {@link PhoneFormat}).
 * A wrong code and a wrong phone get the same answer, and failures are limited per IP,
 * so codes cannot be guessed. Run it inside the caller's transaction.
 */
@Component
public class BookingLookup {

    static final String NOT_FOUND = "No encontramos una reserva con ese código y teléfono.";
    static final String CODE_NOT_FOUND = "No encontramos una reserva con ese código.";

    private final BookingRepository bookings;
    private final AttemptLimiter failures;
    private final CurrentTenant tenant;
    private final PhoneFormat phones;

    public BookingLookup(BookingRepository bookings,
                         @Qualifier(AttemptLimitConfig.BOOKING_LOOKUP) AttemptLimiter failures,
                         CurrentTenant tenant, PhoneFormat phones) {
        this.bookings = bookings;
        this.failures = failures;
        this.tenant = tenant;
        this.phones = phones;
    }

    public Booking find(String code, String phone, String clientIp) {
        return find(code, clientIp, found -> found.belongsTo(phone, phones), NOT_FOUND);
    }

    /**
     * Finds a booking by its code alone. Only for answers that reveal nothing about the customer
     * (e.g. the result of a payment when the customer comes back from the payment page).
     */
    public Booking findByCodeOnly(String code, String clientIp) {
        return find(code, clientIp, found -> true, CODE_NOT_FOUND);
    }

    private Booking find(String code, String clientIp, Predicate<Booking> proof, String notFoundMessage) {
        String key = tenant.companyId().orElseThrow() + "|" + clientIp;
        if (failures.isBlocked(key)) {
            throw new TooManyAttemptsException();
        }
        Optional<Booking> booking = BookingCode.normalize(code)
                .flatMap(bookings::findByCode)
                .filter(proof);
        if (booking.isEmpty()) {
            // A success never resets the counter: a customer with a valid booking cannot use it to keep guessing.
            failures.recordFailure(key);
            throw new NotFoundException(notFoundMessage);
        }
        return booking.get();
    }
}
