package com.reservas.api.core.offering.web.dto;

import java.util.List;

import com.reservas.api.core.booking.web.dto.AffectedBookingResponse;
import com.reservas.api.core.offering.service.ScheduleAdminService.ScheduleChange;

/** The updated rule plus the customers to tell about the change. */
public record ScheduleChangeResponse(ScheduleResponse schedule, List<AffectedBookingResponse> affectedBookings) {

    public static ScheduleChangeResponse from(ScheduleChange change) {
        return new ScheduleChangeResponse(ScheduleResponse.from(change.schedule()),
                change.affectedBookings().stream().map(AffectedBookingResponse::from).toList());
    }
}
