package com.reservas.api.transfers.web.dto;

import java.time.LocalDate;

import com.reservas.api.transfers.service.ExclusiveTripCalendar.AvailableDay;

public record AvailableDayResponse(LocalDate date, int maxPassengers) {

    public static AvailableDayResponse from(AvailableDay day) {
        return new AvailableDayResponse(day.date(), day.maxPassengers());
    }
}
