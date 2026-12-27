package com.reservas.api.core.slot.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingCancelled;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.core.slot.repository.SlotRepository;

/** Company actions on a single slot. */
@Service
public class AdminSlotService {

    private final SlotRepository slots;
    private final BookingRepository bookings;
    private final OfferingAccess offerings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public AdminSlotService(SlotRepository slots, BookingRepository bookings, OfferingAccess offerings,
                            ApplicationEventPublisher events, Clock clock) {
        this.slots = slots;
        this.bookings = bookings;
        this.offerings = offerings;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Cancels the slot and every booking still going on in it (passengers and parcels not picked up),
     * all or nothing. Returns the cancelled bookings, so Carlos can call each customer.
     */
    @Transactional
    public SlotCancellation cancel(Long slotId) {
        Slot slot = slots.findByIdForUpdate(slotId).orElseThrow(() -> new NotFoundException("La salida no existe."));
        offerings.operational(slot.getOffering().getId());
        if (slot.getStatus() == SlotStatus.CANCELLED) {
            throw new BusinessRuleException("La salida ya está cancelada.");
        }
        if (slot.hasDeparted(LocalDateTime.now(clock))) {
            throw new BusinessRuleException("La salida ya partió: no se puede cancelar.");
        }
        List<Booking> active = bookings.findBySlotIdInAndStatusInOrderById(List.of(slotId), BookingStatus.active());
        if (active.stream().anyMatch(booking -> booking.getStatus() == BookingStatus.PICKED_UP)) {
            throw new BusinessRuleException("La salida tiene paquetes ya retirados: no se puede cancelar.");
        }
        for (Booking booking : active) {
            booking.cancel();
            events.publishEvent(BookingCancelled.of(booking));
        }
        slot.cancel();
        return new SlotCancellation(slot, active);
    }

    public record SlotCancellation(Slot slot, List<Booking> cancelledBookings) {
    }
}
