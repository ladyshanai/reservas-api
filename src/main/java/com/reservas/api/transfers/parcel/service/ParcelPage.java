package com.reservas.api.transfers.parcel.service;

import java.util.List;
import java.util.Map;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;

/**
 * One page of a parcel search. {@code total} counts the chosen status; {@code countByStatus}, every status
 * that has matches.
 */
public record ParcelPage(List<Parcel> parcels, int page, int size, long total,
                         Map<BookingStatus, Long> countByStatus) {
}
