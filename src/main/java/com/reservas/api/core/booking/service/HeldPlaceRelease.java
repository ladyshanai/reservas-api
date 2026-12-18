package com.reservas.api.core.booking.service;

import com.reservas.api.core.booking.domain.Booking;

/**
 * Gives back what an expired booking was holding (seats on a slot, a whole day...).
 * The business modules know what each booking holds; core only asks, so it depends on no module.
 */
public interface HeldPlaceRelease {

    /** Called inside the caller's transaction, right after the booking expired. */
    void release(Booking booking);
}
