package com.reservas.api.core.offering.web.dto;

import org.hibernate.validator.constraints.Range;

import com.reservas.api.core.offering.domain.Offering.OfferingBookingRules;

import jakarta.validation.constraints.NotNull;

/** The rules of a service as they should be (PUT). Same limits as the database (V19). */
public record OfferingBookingRulesRequest(
        @NotNull(message = "Indicá los días")
        @Range(min = 1, max = 90, message = "Tiene que ser entre 1 y 90 días") Integer windowDays,
        @NotNull(message = "Indicá las horas")
        @Range(min = 0, max = 72, message = "Tiene que ser entre 0 y 72 horas") Integer minNoticeHours,
        @NotNull(message = "Indicá los lugares")
        @Range(min = 1, max = 10, message = "Tiene que ser entre 1 y 10 lugares") Integer maxSeats) {

    public OfferingBookingRules toRules() {
        return new OfferingBookingRules(windowDays, minNoticeHours, maxSeats);
    }
}
