package com.reservas.api.core.company.web.dto;

import java.time.Instant;

import org.springframework.lang.Nullable;

import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.PaymentMethodSettings.MethodSettings;

/** See {@link MethodSettings}. */
public record PaymentMethodResponse(PaymentMethod method, boolean enabled, boolean available,
                                    @Nullable String instructions, @Nullable String holder, @Nullable String alias,
                                    @Nullable String account, @Nullable Instant updatedAt,
                                    @Nullable String updatedBy) {

    public static PaymentMethodResponse from(MethodSettings settings) {
        return new PaymentMethodResponse(settings.method(), settings.enabled(), settings.available(),
                settings.details().instructions(), settings.details().holder(), settings.details().alias(),
                settings.details().account(), settings.updatedAt(), settings.updatedBy());
    }
}
