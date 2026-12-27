package com.reservas.api.transfers.shared.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(@NotNull(message = "El estado es obligatorio") BookingStatus status) {
}
