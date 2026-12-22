package com.reservas.api.transfers.web.dto;

import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Names and phones travel in the body (never in the URL), so they do not end up in access logs.
 * Without text, every parcel; without status, any status. Pages start at 0.
 */
public record ParcelSearchRequest(
        @Size(max = 120, message = "La búsqueda admite hasta 120 caracteres") String text,
        BookingStatus status,
        @NotNull(message = "La página es obligatoria")
        @Min(value = 0, message = "La página no puede ser negativa")
        @Max(value = 1_000_000, message = "La página es demasiado grande") Integer page,
        @NotNull(message = "El tamaño de página es obligatorio")
        @Min(value = 1, message = "La página debe tener al menos 1 resultado")
        @Max(value = 100, message = "La página admite hasta 100 resultados") Integer size) {
}
