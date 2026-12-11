package com.reservas.api.core.slot.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.slot.domain.Slot;

public record SlotResponse(Long id, LocalDate date, LocalTime departureTime, String route, int freeSeats) {

    public static SlotResponse from(Slot slot) {
        return new SlotResponse(slot.getId(), slot.getDate(), slot.getDepartureTime(), slot.getRoute(),
                slot.freeSeats());
    }
}
