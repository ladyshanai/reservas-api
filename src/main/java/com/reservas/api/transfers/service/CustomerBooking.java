package com.reservas.api.transfers.service;

import java.util.Objects;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.transfers.domain.ExclusiveTrip;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.PassengerTransfer;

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

    public Kind kind() {
        if (parcel != null) {
            return Kind.PARCEL;
        }
        return exclusiveTrip != null ? Kind.EXCLUSIVE_TRIP : Kind.DOOR_TO_DOOR;
    }
}
