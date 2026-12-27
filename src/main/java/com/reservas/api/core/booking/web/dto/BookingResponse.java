package com.reservas.api.core.booking.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

/**
 * Common part of a booking, for who may manage it. It has no internal id: customers name it by its code.
 * paymentDueAt: until when an unpaid booking holds its place, or null.
 */
public record BookingResponse(String code, String offeringName, LocalDate date, LocalTime departureTime,
                              String route, int seats, BookingStatus status, BigDecimal appliedPrice,
                              Instant paymentDueAt, CustomerResponse customer) {

    public static BookingResponse from(Booking booking) {
        LocalTime time = booking.getSlot() == null ? null : booking.getSlot().getDepartureTime();
        String route = booking.getSlot() == null ? null : booking.getSlot().getRouteName();
        return new BookingResponse(booking.getCode(), booking.getOffering().getName(),
                booking.getDate(), time, route, booking.getSeats(), booking.getStatus(), booking.getAppliedPrice(),
                booking.getPaymentDueAt(), CustomerResponse.from(booking.getCustomer()));
    }
}
