package com.reservas.api.core.offering.web.dto;

import com.reservas.api.common.web.PlainText;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** description: left out or blank goes back to the general text of the website. */
public record OfferingDescriptionRequest(
        @Size(max = 200, message = "Usá hasta 200 caracteres")
        @Pattern(regexp = PlainText.ONE_LINE, message = PlainText.INVALID) String description) {
}
