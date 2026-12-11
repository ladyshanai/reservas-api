package com.reservas.api.core.rate.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.reservas.api.core.rate.domain.Rate;

/** Price as the customer sees it: no internal id, only amount and the day it starts. */
public record OfferingRateResponse(BigDecimal amount, String currency, LocalDate validFrom) {

    public static OfferingRateResponse from(Rate rate) {
        return new OfferingRateResponse(rate.getAmount(), rate.getCurrency(), rate.getValidFrom());
    }
}
