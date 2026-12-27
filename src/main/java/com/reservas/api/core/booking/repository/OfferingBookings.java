package com.reservas.api.core.booking.repository;

/** How many bookings of some kind an offering has. */
public record OfferingBookings(Long offeringId, Long bookings) {
}
