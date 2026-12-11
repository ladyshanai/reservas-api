package com.reservas.api.core.slot.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;

/** Slot as the company sees it: capacity, seats sold and status. */
public record AdminSlotResponse(Long id, LocalDate date, LocalTime departureTime, String route, int capacity,
                                int bookedSeats, SlotStatus status) {

    public static AdminSlotResponse from(Slot slot) {
        return new AdminSlotResponse(slot.getId(), slot.getDate(), slot.getDepartureTime(), slot.getRoute(),
                slot.getCapacity(), slot.getBookedSeats(), slot.getStatus());
    }
}
