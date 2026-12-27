package com.reservas.api.core.rate.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.rate.domain.Rate;

/** Price as the customer sees it: option, route (null = the ones without their own), amount and the day it starts. */
public record OfferingRateResponse(String variant, @Nullable Long routeId, BigDecimal amount, String currency,
                                   LocalDate validFrom) {

    public static OfferingRateResponse from(Rate rate) {
        return new OfferingRateResponse(rate.getVariant(), rate.getRouteId(), rate.getAmount(), rate.getCurrency(),
                rate.getValidFrom());
    }
}
