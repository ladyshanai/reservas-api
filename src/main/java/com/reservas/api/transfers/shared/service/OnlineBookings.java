package com.reservas.api.transfers.shared.service;

import java.util.function.Function;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.core.bookingaccess.service.BookingAccesses;

/**
 * Bookings customers make on the web, of any kind: each one is made once and gives its browser access to manage it.
 * Both things happen in the same transaction, so there is never a booking its customer cannot open.
 */
@Service
public class OnlineBookings {

    private final BookingRetries retries;
    private final BookingAccesses accesses;
    private final CustomerBookingService customerBookings;
    private final TransactionOperations transaction;

    public OnlineBookings(BookingRetries retries, BookingAccesses accesses, CustomerBookingService customerBookings,
                          TransactionOperations transaction) {
        this.retries = retries;
        this.accesses = accesses;
        this.customerBookings = customerBookings;
        this.transaction = transaction;
    }

    public BookedOnline book(NewBooking request, Browser browser, Function<NewBooking, CustomerBooking> service) {
        return retries.bookOnce(request.requestId(),
                () -> accesses.repeated(request.requestId(), browser.key(), browser.retrySecret())
                        .map(repeated -> new BookedOnline(
                                customerBookings.find(repeated.bookingCode(), repeated.browserKey()),
                                repeated.browserKey())),
                () -> transaction.execute(status -> {
                    CustomerBooking booked = service.apply(request);
                    return new BookedOnline(booked,
                            accesses.grant(booked.booking().getId(), browser.key(), browser.retrySecret()));
                }));
    }

    /**
     * What a browser sent to be recognized.
     *
     * @param key         its private key, if it already had one
     * @param retrySecret made for this booking request, to get the access again if the answer is lost
     */
    public record Browser(@Nullable String key, @Nullable String retrySecret) {
    }

    /** @param browserKey the key the cookie of the browser must carry from now on */
    public record BookedOnline(CustomerBooking booking, String browserKey) {
    }
}
