package com.reservas.api.core.slot.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.slot.domain.Slot;

/** routeId: to know its price. freeSeats: null if it only takes parcels. */
public record SlotResponse(Long id, LocalDate date, LocalTime departureTime, @Nullable Long routeId,
                           @Nullable String route, @Nullable Integer freeSeats) {

    public static SlotResponse from(Slot slot) {
        return new SlotResponse(slot.getId(), slot.getDate(), slot.getDepartureTime(), slot.getRouteId(),
                slot.getRouteName(), slot.hasSeats() ? slot.freeSeats() : null);
    }
}
