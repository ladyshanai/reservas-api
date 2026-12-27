package com.reservas.api.core.company.web.dto;

import com.reservas.api.common.web.PlainText;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The texts of the home page as they should be (PUT): one left out or blank goes back to the general one. */
public record CompanyHomeRequest(
        @Size(max = 80, message = "Usá hasta 80 caracteres")
        @Pattern(regexp = PlainText.ONE_LINE, message = PlainText.INVALID) String tagline,
        @Size(max = 1000, message = "Usá hasta 1000 caracteres")
        @Pattern(regexp = PlainText.WITH_LINES, message = PlainText.INVALID) String terms) {
}
