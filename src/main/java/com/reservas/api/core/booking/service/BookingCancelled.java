package com.reservas.api.core.booking.service;

import com.reservas.api.core.booking.domain.Booking;

/** Published when a booking is cancelled, by its customer or by the company, inside the same transaction. */
public record BookingCancelled(Long companyId, Long bookingId) {

    public static BookingCancelled of(Booking booking) {
        return new BookingCancelled(booking.getCompanyId(), booking.getId());
    }
}
