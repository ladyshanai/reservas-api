package com.reservas.api.core.offering.web.dto;

import java.time.LocalTime;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The whole rule as it should be (PUT). The day is not changed: create a new rule for another day. */
public record UpdateScheduleRequest(
        LocalTime departureTime,
        @Size(max = 80, message = "El recorrido admite hasta 80 caracteres") String route,
        @Positive(message = "El cupo debe ser mayor a cero") Integer capacity) {
}
