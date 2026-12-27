package com.reservas.api.transfers.shared.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;

/**
 * A booking in the list of "Mis reservas": what its card shows, and nothing else. Names, phones and addresses only
 * come with the whole booking.
 *
 * @param time          when it leaves; for an exclusive trip, the hour of its own
 * @param price         null while the company has not set it
 * @param paymentDueAt  until when it waits for its payment; null if it waits for none
 * @param paymentStatus null if there is no payment recorded
 * @param upcoming      it is still going on: not finished, and its day has not passed
 */
public record MyBookingResponse(String code, String offeringName, LocalDate date, LocalTime time,
                                @Nullable String route, BookingStatus status, @Nullable BigDecimal price,
                                @Nullable Instant paymentDueAt, @Nullable PaymentStatus paymentStatus,
                                boolean upcoming) {

    /** @param trip its exclusive trip, or null if it travels on a departure */
    public static MyBookingResponse from(Booking booking, @Nullable ExclusiveTrip trip,
                                         @Nullable PaymentStatus paymentStatus, LocalDate today) {
        return new MyBookingResponse(booking.getCode(), booking.getOffering().getName(), booking.getDate(),
                trip == null ? booking.getSlot().getDepartureTime() : trip.departure().toLocalTime(),
                trip == null ? booking.getSlot().getRouteName() : trip.getRouteName(),
                booking.getStatus(), booking.getAppliedPrice(),
                booking.getStatus() == BookingStatus.PENDING_PAYMENT ? booking.getPaymentDueAt() : null,
                paymentStatus, booking.isUpcoming(today));
    }
}
