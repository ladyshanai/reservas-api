package com.reservas.api.transfers.shared.web.dto;

import java.time.LocalDateTime;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.web.dto.BookingResponse;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.service.BookingPaymentOptions.PaymentOptions;
import com.reservas.api.transfers.doortodoor.web.dto.PassengerTransferResponse;
import com.reservas.api.transfers.exclusive.web.dto.CustomerExclusiveTripResponse;
import com.reservas.api.transfers.parcel.web.dto.CustomerParcelResponse;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.CustomerBooking.Kind;

/**
 * A booking as its customer sees it. Only the details of its kind are set; the others are null.
 *
 * @param paymentStatus how its payment stands, apart from the status of the booking. Null if there is none recorded.
 * @param paymentOptions how it can still be paid. Null once it no longer waits for its payment.
 * @param cancellation  null when it can be cancelled until the departure
 */
public record CustomerBookingResponse(Kind kind, BookingResponse booking, PassengerTransferResponse transfer,
                                      CustomerParcelResponse parcel,
                                      CustomerExclusiveTripResponse exclusiveTrip,
                                      @Nullable PaymentStatus paymentStatus,
                                      @Nullable PaymentOptions paymentOptions,
                                      @Nullable CancellationNotice cancellation) {

    public static CustomerBookingResponse from(CustomerBooking found, @Nullable PaymentStatus paymentStatus,
                                               @Nullable PaymentOptions paymentOptions, LocalDateTime now) {
        return new CustomerBookingResponse(found.kind(), BookingResponse.from(found.booking()),
                found.transfer() == null ? null : PassengerTransferResponse.from(found.transfer()),
                found.parcel() == null ? null : CustomerParcelResponse.from(found.parcel()),
                found.exclusiveTrip() == null ? null : CustomerExclusiveTripResponse.from(found.exclusiveTrip()),
                paymentStatus, paymentOptions, CancellationNotice.of(found, now));
    }

    /**
     * Until when the customer can cancel it once confirmed, in the time of the company.
     *
     * @param isOver that moment passed: only the company can cancel it now
     */
    public record CancellationNotice(LocalDateTime until, boolean isOver) {

        private static @Nullable CancellationNotice of(CustomerBooking found, LocalDateTime now) {
            Booking booking = found.booking();
            LocalDateTime departure = found.departure();
            return booking.getCancellationNoticeHours() == 0 ? null
                    : new CancellationNotice(booking.cancellableUntil(departure),
                            booking.isPastCancellationNotice(departure, now));
        }
    }
}
