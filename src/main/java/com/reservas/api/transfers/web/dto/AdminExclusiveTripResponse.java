package com.reservas.api.transfers.web.dto;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.domain.ExclusiveTrip;

/** What Carlos sees: the trip, who requested it and how its payment stands (null while nobody tried to pay it). */
public record AdminExclusiveTripResponse(CustomerResponse customer, ExclusiveTripResponse trip,
                                         @Nullable PaymentSummary payment) {

    public static AdminExclusiveTripResponse from(ExclusiveTrip trip, @Nullable PaymentSummary payment) {
        return new AdminExclusiveTripResponse(CustomerResponse.from(trip.getBooking().getCustomer()),
                ExclusiveTripResponse.from(trip), payment);
    }
}
