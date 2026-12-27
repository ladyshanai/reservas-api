package com.reservas.api.transfers.doortodoor.web.dto;

import com.reservas.api.core.booking.web.dto.CustomerRequest;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.transfers.doortodoor.service.DoorToDoorBookingService.DoorToDoorBooking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** paymentMethod: only needed when the company offers more than one. The bookings the company makes ignore it. */
public record CreateDoorToDoorBookingRequest(
        @Valid @NotNull(message = "Tus datos son obligatorios") CustomerRequest customer,
        @NotNull(message = "La salida es obligatoria") Long slotId,
        @NotNull(message = "La cantidad de lugares es obligatoria")
        @Min(value = 1, message = "Debe reservar al menos 1 lugar")
        @Max(value = 10, message = "No se pueden reservar más de 10 lugares") Integer seats,
        @NotBlank(message = "La dirección de origen es obligatoria") @Size(max = 200) String originAddress,
        @NotBlank(message = "La dirección de destino es obligatoria") @Size(max = 200) String destinationAddress,
        @Pattern(regexp = "^[A-Za-z0-9]{2,8}$", message = "El código de vuelo no es válido") String flightCode,
        PaymentMethod paymentMethod) {

    public DoorToDoorBooking toCommand() {
        return new DoorToDoorBooking(slotId, seats, originAddress, destinationAddress, flightCode);
    }
}
