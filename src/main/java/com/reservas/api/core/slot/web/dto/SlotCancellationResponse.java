package com.reservas.api.core.slot.web.dto;

import java.util.List;

import com.reservas.api.core.booking.web.dto.AffectedBookingResponse;
import com.reservas.api.core.slot.service.AdminSlotService.SlotCancellation;

public record SlotCancellationResponse(AdminSlotResponse slot, List<AffectedBookingResponse> affectedBookings) {

    public static SlotCancellationResponse from(SlotCancellation cancellation) {
        return new SlotCancellationResponse(AdminSlotResponse.from(cancellation.slot()),
                cancellation.cancelledBookings().stream().map(AffectedBookingResponse::from).toList());
    }
}
