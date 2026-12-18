package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.booking.web.dto.BookingResponse;
import com.reservas.api.transfers.service.CustomerBooking;
import com.reservas.api.transfers.service.CustomerBooking.Kind;

/** A booking as its customer sees it. Only the details of its kind are set; the others are null. */
public record CustomerBookingResponse(Kind kind, BookingResponse booking, PassengerTransferResponse transfer,
                                      ParcelResponse parcel, ExclusiveTripResponse exclusiveTrip) {

    public static CustomerBookingResponse from(CustomerBooking found) {
        return new CustomerBookingResponse(found.kind(), BookingResponse.from(found.booking()),
                found.transfer() == null ? null : PassengerTransferResponse.from(found.transfer()),
                found.parcel() == null ? null : ParcelResponse.from(found.parcel()),
                found.exclusiveTrip() == null ? null : ExclusiveTripResponse.from(found.exclusiveTrip()));
    }
}
