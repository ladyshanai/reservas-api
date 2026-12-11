package com.reservas.api.core.offering.web.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** dayOfWeek: 1 = Monday ... 7 = Sunday. Without departureTime the day works with times agreed per trip. */
public record CreateScheduleRequest(
        @NotNull(message = "El día es obligatorio")
        @Min(value = 1, message = "El día va de 1 (lunes) a 7 (domingo)")
        @Max(value = 7, message = "El día va de 1 (lunes) a 7 (domingo)") Integer dayOfWeek,
        LocalTime departureTime,
        @Size(max = 80, message = "El recorrido admite hasta 80 caracteres") String route,
        @Positive(message = "El cupo debe ser mayor a cero") Integer capacity) {

    public DayOfWeek day() {
        return DayOfWeek.of(dayOfWeek);
    }
}
