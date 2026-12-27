package com.reservas.api.transfers.shared.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.validation.constraints.NotNull;

/** The new status the customer asks for. */
public record UpdateCustomerBookingRequest(
        @NotNull(message = "El estado es obligatorio") BookingStatus status) {
}
