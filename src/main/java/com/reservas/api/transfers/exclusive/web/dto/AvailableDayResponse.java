package com.reservas.api.transfers.exclusive.web.dto;

import java.time.LocalDate;

import com.reservas.api.transfers.exclusive.service.ExclusiveTripCalendar.AvailableDay;

public record AvailableDayResponse(LocalDate date, int maxPassengers) {

    public static AvailableDayResponse from(AvailableDay day) {
        return new AvailableDayResponse(day.date(), day.maxPassengers());
    }
}
