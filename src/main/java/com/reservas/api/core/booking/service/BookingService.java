package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;

/** Cancellation of a seat booking, by its customer or by the company: frees the seats while the departure has not left. */
@Service
public class BookingService {

    private final SlotRepository slots;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public BookingService(SlotRepository slots, ApplicationEventPublisher events, Clock clock) {
        this.slots = slots;
        this.events = events;
        this.clock = clock;
    }

    /** Runs inside the caller's transaction; the slot row is locked while seats are given back. */
    public void cancelSeats(Booking booking) {
        Slot slot = slots.findByIdForUpdate(booking.getSlot().getId()).orElseThrow();
        if (slot.hasDeparted(LocalDateTime.now(clock))) {
            throw new BusinessRuleException("La salida ya partió: no se puede cancelar.");
        }
        booking.cancel();
        if (booking.getSeats() > 0) {
            slot.releaseSeats(booking.getSeats());
        }
        events.publishEvent(BookingCancelled.of(booking));
    }
}
