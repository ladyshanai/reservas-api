package com.reservas.api.payment.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.payment.service.PaymentService.PaymentResult;

/** Result of a payment: only the booking code and its status, never customer data. */
public record PaymentConfirmationResponse(String bookingCode, BookingStatus status) {

    public static PaymentConfirmationResponse from(PaymentResult result) {
        return new PaymentConfirmationResponse(result.bookingCode(), result.status());
    }
}
