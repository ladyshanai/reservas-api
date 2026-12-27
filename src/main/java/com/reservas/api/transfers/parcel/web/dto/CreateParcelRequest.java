package com.reservas.api.transfers.parcel.web.dto;

import java.math.BigDecimal;

import com.reservas.api.core.booking.web.dto.CustomerRequest;
import com.reservas.api.transfers.parcel.domain.Parcel.ParcelDetails;
import com.reservas.api.transfers.parcel.domain.ParcelSize;
import com.reservas.api.transfers.parcel.domain.ParcelType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateParcelRequest(
        @Valid @NotNull(message = "Tus datos son obligatorios") CustomerRequest customer,
        @NotNull(message = "La salida es obligatoria") Long slotId,
        @NotNull(message = "Indicá si es envío o retiro") ParcelType type,
        @NotBlank(message = "La dirección de origen es obligatoria") @Size(max = 200) String originAddress,
        @NotBlank(message = "La dirección de destino es obligatoria") @Size(max = 200) String destinationAddress,
        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 500, message = "La descripción admite hasta 500 caracteres") String description,
        @NotNull(message = "El tamaño es obligatorio") ParcelSize size,
        boolean cashEnvelope,
        @Positive(message = "El monto declarado debe ser mayor a cero")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 2 decimales") BigDecimal declaredAmount,
        @NotBlank(message = "El nombre de quien entrega es obligatorio") @Size(max = 100) String senderName,
        @NotBlank(message = "El teléfono de quien entrega es obligatorio")
        @Pattern(regexp = "^[0-9 +()\\-]{8,30}$", message = "El teléfono no es válido") String senderPhone,
        @NotBlank(message = "El nombre de quien recibe es obligatorio") @Size(max = 100) String recipientName,
        @NotBlank(message = "El teléfono de quien recibe es obligatorio")
        @Pattern(regexp = "^[0-9 +()\\-]{8,30}$", message = "El teléfono no es válido") String recipientPhone) {

    public ParcelDetails toDetails() {
        return new ParcelDetails(type, originAddress, destinationAddress, description, size, cashEnvelope,
                declaredAmount, senderName, senderPhone, recipientName, recipientPhone);
    }
}
