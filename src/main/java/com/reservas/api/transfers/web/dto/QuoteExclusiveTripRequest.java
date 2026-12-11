package com.reservas.api.transfers.web.dto;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** agreedTime is optional: without it, the time requested by the customer is confirmed. */
public record QuoteExclusiveTripRequest(
        @NotNull(message = "El precio es obligatorio")
        @Positive(message = "El precio debe ser mayor a cero")
        @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 2 decimales") BigDecimal price,
        LocalTime agreedTime) {
}
