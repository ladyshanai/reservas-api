package com.reservas.api.transfers.shared.service;

import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.service.HeldPlaceRelease;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;

/** What a transfer booking holds while unpaid: seats on its slot (door to door) or its day (exclusive trip). */
@Component
public class TransferHeldPlaceRelease implements HeldPlaceRelease {

    private final SlotRepository slots;
    private final ExclusiveTripRepository trips;

    public TransferHeldPlaceRelease(SlotRepository slots, ExclusiveTripRepository trips) {
        this.slots = slots;
        this.trips = trips;
    }

    @Override
    public void release(Booking booking) {
        if (booking.getSlot() != null) {
            if (booking.getSeats() > 0) {
                // Locked like any booking of seats, so the count never goes wrong under concurrent requests.
                slots.findByIdForUpdate(booking.getSlot().getId()).orElseThrow().releaseSeats(booking.getSeats());
            }
            return;
        }
        trips.findByBookingId(booking.getId()).ifPresent(ExclusiveTrip::releaseDay);
    }
}
