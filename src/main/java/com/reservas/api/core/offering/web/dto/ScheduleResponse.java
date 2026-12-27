package com.reservas.api.core.offering.web.dto;

import java.time.LocalTime;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.offering.domain.OfferingSchedule;

/** dayOfWeek: 1 = Monday ... 7 = Sunday. No departureTime = time agreed per trip. */
public record ScheduleResponse(Long id, int dayOfWeek, LocalTime departureTime, @Nullable Long routeId,
                               @Nullable String route, Integer capacity, boolean active) {

    public static ScheduleResponse from(OfferingSchedule rule) {
        return new ScheduleResponse(rule.getId(), rule.getDayOfWeek().getValue(), rule.getDepartureTime(),
                rule.getRouteId(), rule.getRoute() == null ? null : rule.getRoute().getName(),
                rule.getCapacity(), rule.isActive());
    }
}
