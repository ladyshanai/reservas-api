package com.reservas.api.transfers.parcel.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.domain.ParcelSize;
import com.reservas.api.transfers.parcel.domain.ParcelType;

/** A parcel as its customer sees it: like {@link ParcelResponse}, without the internal ids. */
public record CustomerParcelResponse(BookingStatus status, ParcelType type, LocalDate date, LocalTime departureTime,
                                     String route, String originAddress, String destinationAddress,
                                     String description, ParcelSize size, boolean cashEnvelope,
                                     BigDecimal declaredAmount, String senderName, String senderPhone,
                                     String recipientName, String recipientPhone, BigDecimal quotedPrice,
                                     int photoCount) {

    public static CustomerParcelResponse from(Parcel parcel) {
        Booking booking = parcel.getBooking();
        return new CustomerParcelResponse(booking.getStatus(), parcel.getType(), booking.getDate(),
                booking.getSlot().getDepartureTime(), booking.getSlot().getRouteName(), parcel.getOriginAddress(),
                parcel.getDestinationAddress(), parcel.getDescription(), parcel.getSize(), parcel.isCashEnvelope(),
                parcel.getDeclaredAmount(), parcel.getSenderName(), parcel.getSenderPhone(),
                parcel.getRecipientName(), parcel.getRecipientPhone(), booking.getAppliedPrice(),
                parcel.getPhotos().size());
    }
}
