package com.reservas.api.core.booking.domain;

import java.util.EnumSet;
import java.util.Set;

public enum BookingStatus {
    REQUESTED,
    QUOTED,
    /** Fixed-price booking that holds its seats (or day) until it is paid or the time runs out. */
    PENDING_PAYMENT,
    CONFIRMED,
    /** Parcel picked up, on its way. */
    PICKED_UP,
    REJECTED,
    CANCELLED,
    /** Not paid in time: its seats (or day) were given back. */
    EXPIRED,
    /** Trip done or parcel delivered. */
    COMPLETED;

    /** Statuses of a booking that is still going on (it holds a seat, a parcel or a day). */
    public static Set<BookingStatus> active() {
        return EnumSet.of(REQUESTED, QUOTED, PENDING_PAYMENT, CONFIRMED, PICKED_UP);
    }
}
