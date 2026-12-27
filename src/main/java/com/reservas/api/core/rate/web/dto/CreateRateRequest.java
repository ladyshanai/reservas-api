package com.reservas.api.core.rate.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/** Optional: without {@code variant}, the offering's single price; without {@code routeId}, the one of every route. */
public record CreateRateRequest(
        @Pattern(regexp = "[A-Z_]{1,20}", message = "La opción de precio no es válida") String variant,
        Long routeId,
        @NotNull(message = "El precio es obligatorio")
        @Positive(message = "El precio debe ser mayor a cero")
        @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 2 decimales") BigDecimal amount,
        @NotNull(message = "La fecha de vigencia es obligatoria") LocalDate validFrom) {
}
