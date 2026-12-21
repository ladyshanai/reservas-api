package com.reservas.api.common.web.dto;

import java.time.LocalDate;

import com.reservas.api.common.calendar.CalendarDay;
import com.reservas.api.common.calendar.DayAvailability;

/** A day of a public calendar. Never carries customers or booking counts. */
public record CalendarDayResponse(LocalDate date, DayAvailability status) {

    public static CalendarDayResponse from(CalendarDay day) {
        return new CalendarDayResponse(day.date(), day.status());
    }
}
