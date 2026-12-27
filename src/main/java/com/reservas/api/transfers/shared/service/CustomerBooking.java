package com.reservas.api.transfers.shared.service;

import java.time.LocalDateTime;
import java.util.Objects;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.parcel.domain.Parcel;

/** A booking as its customer sees it: the common part plus the details of its kind (only one is set). */
public record CustomerBooking(Booking booking, PassengerTransfer transfer, Parcel parcel, ExclusiveTrip exclusiveTrip) {

    public enum Kind { DOOR_TO_DOOR, PARCEL, EXCLUSIVE_TRIP }

    public CustomerBooking {
        Objects.requireNonNull(booking, "booking");
    }

    public static CustomerBooking of(PassengerTransfer transfer) {
        return new CustomerBooking(transfer.getBooking(), transfer, null, null);
    }

    public static CustomerBooking of(Parcel parcel) {
        return new CustomerBooking(parcel.getBooking(), null, parcel, null);
    }

    public static CustomerBooking of(ExclusiveTrip trip) {
        return new CustomerBooking(trip.getBooking(), null, null, trip);
    }

    /** When it leaves: the departure it travels on, or the hour of its own trip. */
    public LocalDateTime departure() {
        return exclusiveTrip != null ? exclusiveTrip.departure() : booking.getSlot().departsAt();
    }

    public Kind kind() {
        if (parcel != null) {
            return Kind.PARCEL;
        }
        return exclusiveTrip != null ? Kind.EXCLUSIVE_TRIP : Kind.DOOR_TO_DOOR;
    }
}
