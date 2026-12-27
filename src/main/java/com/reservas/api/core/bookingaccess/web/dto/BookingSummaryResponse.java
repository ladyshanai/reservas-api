package com.reservas.api.core.bookingaccess.web.dto;

import java.time.LocalDate;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

/** All that anyone with the code of a booking may know: nothing about its customer, its price or its payment. */
public record BookingSummaryResponse(String code, String offeringName, LocalDate date, BookingStatus status) {

    public static BookingSummaryResponse from(Booking booking) {
        return new BookingSummaryResponse(booking.getCode(), booking.getOffering().getName(), booking.getDate(),
                booking.getStatus());
    }
}
