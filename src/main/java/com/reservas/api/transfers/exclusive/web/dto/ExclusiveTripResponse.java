package com.reservas.api.transfers.exclusive.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;

public record ExclusiveTripResponse(Long id, Long bookingId, String bookingCode, BookingStatus status, LocalDate date,
                                    LocalTime requestedTime, LocalTime agreedTime, @Nullable String route,
                                    String originAddress, String destinationAddress, int passengers,
                                    String flightCode, BigDecimal quotedPrice) {

    public static ExclusiveTripResponse from(ExclusiveTrip trip) {
        Booking booking = trip.getBooking();
        return new ExclusiveTripResponse(trip.getId(), booking.getId(), booking.getCode(), booking.getStatus(),
                booking.getDate(),
                trip.getRequestedTime(), trip.getAgreedTime(), trip.getRouteName(), trip.getOriginAddress(),
                trip.getDestinationAddress(), trip.getPassengers(), trip.getFlightCode(),
                booking.getAppliedPrice());
    }
}
