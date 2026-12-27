package com.reservas.api.core.offering.web.dto;

import com.reservas.api.core.offering.domain.OfferingStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateOfferingStatusRequest(@NotNull(message = "El estado es obligatorio") OfferingStatus status) {
}
