package com.reservas.api.transfers.parcel.web.dto;

import java.util.List;
import java.util.Map;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.service.ParcelPage;

/** {@code page} is the one really sent: the last one when the requested page no longer exists. */
public record ParcelPageResponse(List<AdminParcelResponse> items, int page, int size, long total,
                                 Map<BookingStatus, Long> countByStatus) {

    public static ParcelPageResponse from(ParcelPage result) {
        return new ParcelPageResponse(result.parcels().stream().map(AdminParcelResponse::from).toList(),
                result.page(), result.size(), result.total(), result.countByStatus());
    }
}
