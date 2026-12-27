package com.reservas.api.core.company.web.dto;

import org.hibernate.validator.constraints.Range;

import com.reservas.api.core.company.domain.CompanySettings.BookingRules;

import jakarta.validation.constraints.NotNull;

/** The booking rules as they should be (PUT). Same limits as the database (V19). */
public record BookingRulesRequest(
        @NotNull(message = "Indicá cuántas reservas")
        @Range(min = 1, max = 20, message = "Tiene que ser entre 1 y 20 reservas") Integer dailyBookingLimit,
        @NotNull(message = "Indicá los minutos")
        @Range(min = 15, max = 120, message = "Tiene que ser entre 15 y 120 minutos") Integer paymentMinutes,
        @NotNull(message = "Indicá las horas")
        @Range(min = 1, max = 72, message = "Tiene que ser entre 1 y 72 horas") Integer manualPaymentHours,
        @NotNull(message = "Indicá las horas")
        @Range(min = 0, max = 72, message = "Tiene que ser entre 0 y 72 horas") Integer cancellationNoticeHours) {

    public BookingRules toRules() {
        return new BookingRules(dailyBookingLimit, paymentMinutes, manualPaymentHours, cancellationNoticeHours);
    }
}
