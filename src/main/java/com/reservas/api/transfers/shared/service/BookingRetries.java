package com.reservas.api.transfers.shared.service;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Makes each booking request count once. If the answer got lost and the same request comes again, it gets the
 * booking already made: it takes no more seats, does not count towards the daily limit and sends no other message.
 */
@Service
public class BookingRetries {

    private static final Logger log = LoggerFactory.getLogger(BookingRetries.class);

    /**
     * Not transactional on purpose: {@code booking} runs in its own transaction, so if it fails because the
     * first request finished meanwhile (or took the last seat), the booking made by that one is found.
     *
     * @param alreadyMade finds what the request already made, checking that who asks may see it
     */
    public <T> T bookOnce(UUID requestId, Supplier<Optional<T>> alreadyMade, Supplier<T> booking) {
        if (requestId == null) {
            return booking.get();
        }
        Optional<T> found = find(alreadyMade);
        if (found.isPresent()) {
            return found.get();
        }
        try {
            return booking.get();
        } catch (RuntimeException e) {
            return find(alreadyMade).orElseThrow(() -> e);
        }
    }

    private static <T> Optional<T> find(Supplier<Optional<T>> alreadyMade) {
        Optional<T> found = alreadyMade.get();
        found.ifPresent(booking -> log.info("Pedido repetido: se devuelve la reserva ya hecha."));
        return found;
    }
}
