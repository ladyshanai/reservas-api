package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;

/** Customer's own bookings: listing and cancellation. */
@Service
public class BookingService {

    private final BookingRepository bookings;
    private final SlotRepository slots;
    private final Clock clock;

    public BookingService(BookingRepository bookings, SlotRepository slots, Clock clock) {
        this.bookings = bookings;
        this.slots = slots;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Booking> listOwn(Long userId) {
        return bookings.findByUserIdOrderByDateDescIdDesc(userId);
    }

    /** Only cancellation is allowed from the customer side. Someone else's booking answers 404. */
    @Transactional
    public Booking changeStatus(Long bookingId, Long userId, BookingStatus newStatus) {
        if (newStatus != BookingStatus.CANCELLED) {
            throw new BusinessRuleException("Solo se puede cancelar la reserva.");
        }
        Booking booking = bookings.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new NotFoundException("La reserva no existe."));
        if (booking.getSlot() != null) {
            Slot slot = slots.findByIdForUpdate(booking.getSlot().getId()).orElseThrow();
            if (slot.hasDeparted(LocalDateTime.now(clock))) {
                throw new BusinessRuleException("La salida ya partió: no se puede cancelar.");
            }
            booking.cancel();
            if (booking.getSeats() > 0) {
                slot.releaseSeats(booking.getSeats());
            }
        } else {
            booking.cancel();
        }
        return booking;
    }
}
