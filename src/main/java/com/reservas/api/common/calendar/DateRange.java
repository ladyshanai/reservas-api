package com.reservas.api.common.calendar;

import java.time.LocalDate;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * Dates asked for by a public calendar, both included. The span is capped so an anonymous
 * request can never make the server walk an unbounded range.
 */
public record DateRange(LocalDate from, LocalDate to) {

    public static final int MAX_DAYS = 90;

    public DateRange {
        if (from == null || to == null || to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new BusinessRuleException("El rango de fechas debe ser válido y de hasta " + MAX_DAYS + " días.");
        }
    }
}
