package com.reservas.api.core.slot.web.dto;

import com.reservas.api.core.slot.domain.SlotStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateSlotStatusRequest(@NotNull(message = "El estado es obligatorio") SlotStatus status) {
}
