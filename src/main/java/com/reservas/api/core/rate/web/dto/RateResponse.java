package com.reservas.api.core.rate.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.rate.domain.Rate;

public record RateResponse(Long id, String variant, @Nullable Long routeId, BigDecimal amount, String currency,
                           LocalDate validFrom) {

    public static RateResponse from(Rate rate) {
        return new RateResponse(rate.getId(), rate.getVariant(), rate.getRouteId(), rate.getAmount(), rate.getCurrency(),
                rate.getValidFrom());
    }
}
