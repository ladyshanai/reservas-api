package com.reservas.api.transfers.exclusive.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;

/** An exclusive trip as its customer sees it: like {@link ExclusiveTripResponse}, without the internal ids. */
public record CustomerExclusiveTripResponse(BookingStatus status, LocalDate date, LocalTime requestedTime,
                                            LocalTime agreedTime, @Nullable String route, String originAddress,
                                            String destinationAddress, int passengers, String flightCode,
                                            BigDecimal quotedPrice) {

    public static CustomerExclusiveTripResponse from(ExclusiveTrip trip) {
        Booking booking = trip.getBooking();
        return new CustomerExclusiveTripResponse(booking.getStatus(), booking.getDate(), trip.getRequestedTime(),
                trip.getAgreedTime(), trip.getRouteName(), trip.getOriginAddress(), trip.getDestinationAddress(),
                trip.getPassengers(), trip.getFlightCode(), booking.getAppliedPrice());
    }
}
