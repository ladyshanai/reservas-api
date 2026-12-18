package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.transfers.domain.ExclusiveTrip;

/** What Carlos sees: the trip plus who requested it. */
public record AdminExclusiveTripResponse(CustomerResponse customer, ExclusiveTripResponse trip) {

    public static AdminExclusiveTripResponse from(ExclusiveTrip trip) {
        return new AdminExclusiveTripResponse(CustomerResponse.from(trip.getBooking().getCustomer()),
                ExclusiveTripResponse.from(trip));
    }
}
