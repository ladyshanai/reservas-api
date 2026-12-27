package com.reservas.api.transfers.exclusive.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.reservas.api.payment.service.PaymentSummaries;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.exclusive.web.dto.AdminExclusiveTripResponse;

/** Exclusive trips as the panel shows them: each one with how its payment stands. */
@Component
public class AdminExclusiveTripResponses {

    private final PaymentSummaries payments;

    public AdminExclusiveTripResponses(PaymentSummaries payments) {
        this.payments = payments;
    }

    public List<AdminExclusiveTripResponse> of(List<ExclusiveTrip> trips) {
        Map<Long, PaymentSummary> byBooking = payments.of(
                trips.stream().map(trip -> trip.getBooking().getId()).toList());
        return trips.stream()
                .map(trip -> AdminExclusiveTripResponse.from(trip, byBooking.get(trip.getBooking().getId())))
                .toList();
    }

    public AdminExclusiveTripResponse of(ExclusiveTrip trip) {
        return of(List.of(trip)).getFirst();
    }
}
