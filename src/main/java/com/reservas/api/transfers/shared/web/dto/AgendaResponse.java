package com.reservas.api.transfers.shared.web.dto;

import java.time.LocalDate;
import java.util.List;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.core.slot.web.dto.AdminSlotResponse;
import com.reservas.api.transfers.exclusive.web.dto.AdminExclusiveTripResponse;
import com.reservas.api.transfers.parcel.web.dto.AdminParcelResponse;

/** One working day of the company. */
public record AgendaResponse(LocalDate date, List<AgendaSlot> slots, List<AdminExclusiveTripResponse> exclusiveTrips) {

    /** parcelsClosed: the company no longer takes new parcels on this departure. */
    public record AgendaSlot(AdminSlotResponse slot, String offeringCode, String offeringName,
                             List<AgendaPassenger> passengers,
                             List<AdminParcelResponse> parcels, boolean parcelsClosed) {
    }

    public record AgendaPassenger(Long bookingId, String bookingCode, BookingStatus status, int seats,
                                  CustomerResponse customer,
                                  String originAddress, String destinationAddress, String flightCode) {
    }
}
