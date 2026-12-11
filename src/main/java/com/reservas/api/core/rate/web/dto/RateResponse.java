package com.reservas.api.core.rate.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.reservas.api.core.rate.domain.Rate;

public record RateResponse(Long id, BigDecimal amount, String currency, LocalDate validFrom) {

    public static RateResponse from(Rate rate) {
        return new RateResponse(rate.getId(), rate.getAmount(), rate.getCurrency(), rate.getValidFrom());
    }
}
