package com.reservas.api.core.booking.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

/** A booking touched by an admin change, with the contact data Carlos needs to call the customer. */
public record AffectedBookingResponse(Long bookingId, String offeringName, LocalDate date, LocalTime departureTime,
                                      int seats, BookingStatus status, String customerName, String customerPhone) {

    public static AffectedBookingResponse from(Booking booking) {
        LocalTime time = booking.getSlot() == null ? null : booking.getSlot().getDepartureTime();
        return new AffectedBookingResponse(booking.getId(), booking.getOffering().getName(), booking.getDate(),
                time, booking.getSeats(), booking.getStatus(), booking.getUser().getName(),
                booking.getUser().getPhone());
    }
}
