package com.reservas.api.transfers.parcel.web.dto;

import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.transfers.parcel.domain.Parcel;

/** What Carlos sees: the parcel, the service it was booked on and who requested it, to contact the customer. */
public record AdminParcelResponse(CustomerResponse customer, String offeringName, ParcelResponse parcel) {

    public static AdminParcelResponse from(Parcel parcel) {
        return new AdminParcelResponse(CustomerResponse.from(parcel.getBooking().getCustomer()),
                parcel.getBooking().getOffering().getName(), ParcelResponse.from(parcel));
    }
}
