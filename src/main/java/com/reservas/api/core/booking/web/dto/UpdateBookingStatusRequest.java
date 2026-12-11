package com.reservas.api.core.booking.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateBookingStatusRequest(@NotNull(message = "El estado es obligatorio") BookingStatus status) {
}
