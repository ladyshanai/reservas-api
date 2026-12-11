package com.reservas.api.core.booking.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

public record BookingResponse(Long id, String offeringName, LocalDate date, LocalTime departureTime,
                              String route, int seats, BookingStatus status, BigDecimal appliedPrice) {

    public static BookingResponse from(Booking booking) {
        LocalTime time = booking.getSlot() == null ? null : booking.getSlot().getDepartureTime();
        String route = booking.getSlot() == null ? null : booking.getSlot().getRoute();
        return new BookingResponse(booking.getId(), booking.getOffering().getName(), booking.getDate(), time,
                route, booking.getSeats(), booking.getStatus(), booking.getAppliedPrice());
    }
}
