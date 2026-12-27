package com.reservas.api.core.offering.web.dto;

import jakarta.validation.constraints.NotNull;

/** shared: it travels on the departures of its base service; otherwise, on its own. */
public record OfferingDeparturesRequest(@NotNull(message = "Indicá en qué salidas viaja") Boolean shared) {
}
