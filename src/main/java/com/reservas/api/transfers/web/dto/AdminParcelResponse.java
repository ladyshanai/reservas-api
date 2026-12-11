package com.reservas.api.transfers.web.dto;

import com.reservas.api.transfers.domain.Parcel;

/** What Carlos sees: the parcel plus who requested it, to contact the customer. */
public record AdminParcelResponse(CustomerSummary customer, ParcelResponse parcel) {

    public static AdminParcelResponse from(Parcel parcel) {
        return new AdminParcelResponse(CustomerSummary.from(parcel.getBooking().getUser()),
                ParcelResponse.from(parcel));
    }
}
