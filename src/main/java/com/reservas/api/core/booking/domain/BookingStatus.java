package com.reservas.api.core.booking.domain;

import java.util.EnumSet;
import java.util.Set;

public enum BookingStatus {
    REQUESTED,
    QUOTED,
    CONFIRMED,
    /** Parcel picked up, on its way. */
    PICKED_UP,
    REJECTED,
    CANCELLED,
    /** Trip done or parcel delivered. */
    COMPLETED;

    /** Statuses of a booking that is still going on (it holds a seat, a parcel or a day). */
    public static Set<BookingStatus> active() {
        return EnumSet.of(REQUESTED, QUOTED, CONFIRMED, PICKED_UP);
    }
}
