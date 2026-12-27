package com.reservas.api.core.route.web.dto;

import com.reservas.api.core.route.domain.Route.RouteDetails;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** onRequest: offered in the trips whose time is agreed with each customer. */
public record CreateRouteRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 80, message = "El nombre admite hasta 80 caracteres") String name,
        @NotBlank(message = "El origen es obligatorio")
        @Size(max = 80, message = "El origen admite hasta 80 caracteres") String origin,
        @NotBlank(message = "El destino es obligatorio")
        @Size(max = 80, message = "El destino admite hasta 80 caracteres") String destination,
        @NotNull(message = "Indicá si se ofrece en viajes a pedido") Boolean onRequest) {

    public RouteDetails toDetails() {
        return new RouteDetails(name, origin, destination, onRequest);
    }
}
