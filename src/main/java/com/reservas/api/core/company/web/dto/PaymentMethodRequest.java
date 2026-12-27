package com.reservas.api.core.company.web.dto;

import com.reservas.api.core.company.domain.PaymentDetails;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.PaymentMethodSettings.MethodChange;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A payment method as it should be (PUT). Same limits as the database (V21). */
public record PaymentMethodRequest(
        @NotNull(message = "Indicá si está activo") Boolean enabled,
        @Size(max = 300, message = "Usá hasta 300 caracteres")
        @Pattern(regexp = TEXT_WITH_LINES, message = INVALID_TEXT) String instructions,
        @Size(max = 120, message = "Usá hasta 120 caracteres")
        @Pattern(regexp = "[^\\p{Cntrl}]*", message = INVALID_TEXT) String holder,
        @Pattern(regexp = "|[A-Za-z0-9.-]{6,20}",
                message = "El alias lleva entre 6 y 20 letras, números, puntos o guiones") String alias,
        @Pattern(regexp = "|[0-9]{22}", message = "El CBU o CVU tiene 22 números") String account,
        @Size(max = 72, message = "La contraseña es muy larga") String currentPassword) {

    private static final String TEXT_WITH_LINES = "[^\\p{Cntrl}\\n]*(\\n[^\\p{Cntrl}\\n]*)*";
    private static final String INVALID_TEXT = "Tiene caracteres que no se pueden usar";

    public MethodChange toChange(PaymentMethod method) {
        return new MethodChange(method, enabled, new PaymentDetails(instructions, holder, alias, account));
    }

    /** Keeps the password and the account out of logs. */
    @Override
    public String toString() {
        return "PaymentMethodRequest[]";
    }
}
