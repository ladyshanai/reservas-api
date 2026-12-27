package com.reservas.api.transfers.parcel.web.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.reservas.api.core.slot.web.dto.SlotResponse;
import com.reservas.api.transfers.parcel.service.ParcelSlotService.ParcelDeparture;

/** The departure, plus whether it still takes parcels. */
public record ParcelSlotResponse(@JsonUnwrapped SlotResponse slot, boolean takesParcels) {

    public static ParcelSlotResponse from(ParcelDeparture departure) {
        return new ParcelSlotResponse(SlotResponse.from(departure.slot()), departure.takesParcels());
    }
}
