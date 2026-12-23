package com.reservas.api.transfers.service;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.reservas.api.core.booking.domain.Customer;

/**
 * Makes each booking request count once. If the answer got lost and the customer sends the same request again,
 * they get the booking already made: it takes no more seats, does not count towards the daily limit
 * and sends no other message.
 */
@Service
public class BookingRetries {

    private static final Logger log = LoggerFactory.getLogger(BookingRetries.class);

    private final CustomerBookingService customerBookings;

    public BookingRetries(CustomerBookingService customerBookings) {
        this.customerBookings = customerBookings;
    }

    /**
     * Not transactional on purpose: {@code booking} runs in its own transaction, so if it fails because the
     * first request finished meanwhile (or took the last seat), the booking made by that one is found.
     */
    public CustomerBooking bookOnce(UUID requestId, Customer customer, Supplier<CustomerBooking> booking) {
        if (requestId == null) {
            return booking.get();
        }
        Optional<CustomerBooking> alreadyMade = findMadeBy(requestId, customer);
        if (alreadyMade.isPresent()) {
            return alreadyMade.get();
        }
        try {
            return booking.get();
        } catch (RuntimeException e) {
            return findMadeBy(requestId, customer).orElseThrow(() -> e);
        }
    }

    private Optional<CustomerBooking> findMadeBy(UUID requestId, Customer customer) {
        Optional<CustomerBooking> found = customerBookings.findMadeBy(requestId, customer);
        found.ifPresent(booking -> log.info("Pedido repetido: se devuelve la reserva ya hecha."));
        return found;
    }
}
