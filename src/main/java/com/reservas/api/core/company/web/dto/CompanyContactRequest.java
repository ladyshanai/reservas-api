package com.reservas.api.core.company.web.dto;

import com.reservas.api.common.phone.ValidPhone;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** The whole contact as it should be (PUT): what is left out or blank stops being shown. */
public record CompanyContactRequest(
        @Size(max = 30, message = "El teléfono admite hasta 30 caracteres") @ValidPhone String whatsapp,
        @Email(message = "El email no es válido")
        @Size(max = 254, message = "El email es demasiado largo") String email) {
}
