package com.reservas.api.core.bookingaccess.service;

import java.time.Clock;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent;
import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent.Type;
import com.reservas.api.core.bookingaccess.repository.BookingAccessEventRepository;

/** Writes down what happens with accesses and codes, in the same transaction that makes it happen. */
@Component
class BookingAccessAudit {

    private final BookingAccessEventRepository events;
    private final Clock clock;

    BookingAccessAudit(BookingAccessEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    void record(Long bookingId, Type type) {
        record(bookingId, type, null);
    }

    void record(Long bookingId, Type type, @Nullable Long userId) {
        events.save(new BookingAccessEvent(bookingId, type, userId, clock.instant()));
    }
}
