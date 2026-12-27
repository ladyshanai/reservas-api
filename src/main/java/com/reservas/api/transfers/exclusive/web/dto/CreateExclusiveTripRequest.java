package com.reservas.api.transfers.exclusive.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.reservas.api.core.booking.web.dto.CustomerRequest;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip.TripDetails;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * routeId is only for companies that offer routes in these trips. The passenger limit per day comes from data and is
 * checked by the service; 20 is only a sanity cap.
 * paymentMethod is only needed when the company offers more than one.
 */
public record CreateExclusiveTripRequest(
        @Valid @NotNull(message = "Tus datos son obligatorios") CustomerRequest customer,
        @NotNull(message = "La fecha es obligatoria") LocalDate date,
        @NotNull(message = "El horario es obligatorio") LocalTime requestedTime,
        Long routeId,
        @NotBlank(message = "La dirección de origen es obligatoria") @Size(max = 200) String originAddress,
        @NotBlank(message = "La dirección de destino es obligatoria") @Size(max = 200) String destinationAddress,
        @NotNull(message = "La cantidad de pasajeros es obligatoria")
        @Min(value = 1, message = "Debe viajar al menos 1 pasajero")
        @Max(value = 20, message = "Demasiados pasajeros") Integer passengers,
        @Pattern(regexp = "^[A-Za-z0-9]{2,8}$", message = "El código de vuelo no es válido") String flightCode,
        PaymentMethod paymentMethod) {

    public TripDetails toDetails() {
        return new TripDetails(date, requestedTime, routeId, originAddress, destinationAddress, passengers,
                flightCode);
    }
}
