package com.reservas.api.transfers.shared.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Component;

import com.reservas.api.payment.service.BookingPaymentOptions;
import com.reservas.api.payment.service.PaymentSummaries;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;

/** A booking as its customer sees it, with how its payment stands: a confirmed booking may still be unpaid. */
@Component
public class CustomerBookingResponses {

    private final PaymentSummaries payments;
    private final BookingPaymentOptions options;
    private final Clock clock;

    public CustomerBookingResponses(PaymentSummaries payments, BookingPaymentOptions options, Clock clock) {
        this.payments = payments;
        this.options = options;
        this.clock = clock;
    }

    public CustomerBookingResponse of(CustomerBooking found) {
        return CustomerBookingResponse.from(found, payments.statusOf(found.booking().getId()).orElse(null),
                options.of(found.booking()).orElse(null),
                LocalDateTime.now(clock));
    }
}
