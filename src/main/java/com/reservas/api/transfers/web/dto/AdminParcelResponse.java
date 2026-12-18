package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.transfers.domain.Parcel;

/** What Carlos sees: the parcel plus who requested it, to contact the customer. */
public record AdminParcelResponse(CustomerResponse customer, ParcelResponse parcel) {

    public static AdminParcelResponse from(Parcel parcel) {
        return new AdminParcelResponse(CustomerResponse.from(parcel.getBooking().getCustomer()),
                ParcelResponse.from(parcel));
    }
}
