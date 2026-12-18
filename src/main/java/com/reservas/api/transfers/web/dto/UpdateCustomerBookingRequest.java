package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The customer proves the booking is theirs with the phone, and asks for the new status. */
public record UpdateCustomerBookingRequest(
        @NotBlank(message = "El teléfono es obligatorio") @Size(max = 30) String phone,
        @NotNull(message = "El estado es obligatorio") BookingStatus status) {
}
