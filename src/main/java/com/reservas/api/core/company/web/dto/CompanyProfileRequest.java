package com.reservas.api.core.company.web.dto;

import com.reservas.api.core.company.domain.BrandColors;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The whole brand as it should be (PUT). The logo goes apart. */
public record CompanyProfileRequest(
        @NotBlank(message = "Indicá el nombre")
        @Size(max = 120, message = "El nombre admite hasta 120 caracteres")
        @Pattern(regexp = "[^\\p{Cntrl}]*", message = "El nombre tiene caracteres que no se pueden usar") String name,
        @NotNull(message = "Elegí el color principal")
        @Pattern(regexp = HEX_COLOR, message = "El color no es válido") String primaryColor,
        @NotNull(message = "Elegí el color secundario")
        @Pattern(regexp = HEX_COLOR, message = "El color no es válido") String secondaryColor) {

    private static final String HEX_COLOR = "#[0-9A-Fa-f]{6}";

    public BrandColors toColors() {
        return new BrandColors(primaryColor, secondaryColor);
    }
}
