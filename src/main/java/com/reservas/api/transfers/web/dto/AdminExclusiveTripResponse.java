package com.reservas.api.transfers.web.dto;

import com.reservas.api.transfers.domain.ExclusiveTrip;

/** What Carlos sees: the trip plus who requested it. */
public record AdminExclusiveTripResponse(CustomerSummary customer, ExclusiveTripResponse trip) {

    public static AdminExclusiveTripResponse from(ExclusiveTrip trip) {
        return new AdminExclusiveTripResponse(CustomerSummary.from(trip.getBooking().getUser()),
                ExclusiveTripResponse.from(trip));
    }
}
