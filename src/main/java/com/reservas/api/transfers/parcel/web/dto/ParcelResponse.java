package com.reservas.api.transfers.parcel.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.domain.ParcelPhoto;
import com.reservas.api.transfers.parcel.domain.ParcelSize;
import com.reservas.api.transfers.parcel.domain.ParcelType;

public record ParcelResponse(Long id, Long bookingId, String bookingCode, BookingStatus status, ParcelType type,
                             LocalDate date,
                             LocalTime departureTime, @Nullable Long routeId, @Nullable String route,
                             String originAddress,
                             String destinationAddress, String description, ParcelSize size,
                             boolean cashEnvelope, BigDecimal declaredAmount, String senderName,
                             String senderPhone, String recipientName, String recipientPhone,
                             BigDecimal quotedPrice, List<Long> photoIds) {

    public static ParcelResponse from(Parcel parcel) {
        Booking booking = parcel.getBooking();
        return new ParcelResponse(parcel.getId(), booking.getId(), booking.getCode(), booking.getStatus(),
                parcel.getType(),
                booking.getDate(), booking.getSlot().getDepartureTime(), booking.getSlot().getRouteId(),
                booking.getSlot().getRouteName(),
                parcel.getOriginAddress(), parcel.getDestinationAddress(), parcel.getDescription(),
                parcel.getSize(), parcel.isCashEnvelope(), parcel.getDeclaredAmount(), parcel.getSenderName(),
                parcel.getSenderPhone(), parcel.getRecipientName(), parcel.getRecipientPhone(),
                booking.getAppliedPrice(), parcel.getPhotos().stream().map(ParcelPhoto::getId).toList());
    }
}
