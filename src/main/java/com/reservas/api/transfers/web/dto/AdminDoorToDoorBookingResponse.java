package com.reservas.api.transfers.web.dto;

import java.time.LocalTime;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.transfers.domain.PassengerTransfer;

/** One door-to-door booking as Carlos sees it in the panel: the departure, who travels and where to. */
public record AdminDoorToDoorBookingResponse(Long bookingId, String bookingCode, BookingStatus status, int seats,
                                             CustomerResponse customer, LocalTime departureTime, String route,
                                             String offeringName, String originAddress,
                                             String destinationAddress, String flightCode) {

    public static AdminDoorToDoorBookingResponse from(PassengerTransfer transfer) {
        Booking booking = transfer.getBooking();
        Slot slot = booking.getSlot();
        return new AdminDoorToDoorBookingResponse(booking.getId(), booking.getCode(), booking.getStatus(),
                booking.getSeats(), CustomerResponse.from(booking.getCustomer()), slot.getDepartureTime(),
                slot.getRoute(), slot.getOffering().getName(), transfer.getOriginAddress(),
                transfer.getDestinationAddress(), transfer.getFlightCode());
    }
}
