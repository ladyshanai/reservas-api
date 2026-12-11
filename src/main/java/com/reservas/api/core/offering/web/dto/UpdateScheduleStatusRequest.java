package com.reservas.api.core.offering.web.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateScheduleStatusRequest(@NotNull(message = "Indicá si el horario queda activo") Boolean active) {
}
