package com.reservas.api.transfers.doortodoor.web.dto;

import com.reservas.api.core.booking.web.dto.BookingResponse;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.CustomerBooking.Kind;

/** A booking the company just made for a customer. bookingId: to act on it from the panel. */
public record ManualBookingResponse(Long bookingId, Kind kind, BookingResponse booking,
                                    PassengerTransferResponse transfer) {

    public static ManualBookingResponse from(CustomerBooking made) {
        return new ManualBookingResponse(made.booking().getId(), made.kind(), BookingResponse.from(made.booking()),
                PassengerTransferResponse.from(made.transfer()));
    }
}
