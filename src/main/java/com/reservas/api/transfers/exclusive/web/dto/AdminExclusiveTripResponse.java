package com.reservas.api.transfers.exclusive.web.dto;

import java.time.Instant;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;

/**
 * What the company sees: the trip, its service and who requested it. paymentDueAt: until when an unpaid one holds its
 * day. paymentMethod: how its customer chose to pay. payment: null while nobody tried to pay it.
 */
public record AdminExclusiveTripResponse(CustomerResponse customer, String offeringName, ExclusiveTripResponse trip,
                                         Instant paymentDueAt, @Nullable PaymentMethod paymentMethod,
                                         @Nullable PaymentSummary payment) {

    public static AdminExclusiveTripResponse from(ExclusiveTrip trip, @Nullable PaymentSummary payment) {
        return new AdminExclusiveTripResponse(CustomerResponse.from(trip.getBooking().getCustomer()),
                trip.getBooking().getOffering().getName(), ExclusiveTripResponse.from(trip),
                trip.getBooking().getPaymentDueAt(), trip.getBooking().getPaymentMethod(), payment);
    }
}
