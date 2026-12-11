package com.reservas.api.core.offering.web.dto;

import java.time.LocalTime;

import com.reservas.api.core.offering.domain.OfferingSchedule;

/** dayOfWeek: 1 = Monday ... 7 = Sunday. No departureTime = time agreed per trip. */
public record ScheduleResponse(Long id, int dayOfWeek, LocalTime departureTime, String route, Integer capacity,
                               boolean active) {

    public static ScheduleResponse from(OfferingSchedule rule) {
        return new ScheduleResponse(rule.getId(), rule.getDayOfWeek().getValue(), rule.getDepartureTime(),
                rule.getRoute(), rule.getCapacity(), rule.isActive());
    }
}
