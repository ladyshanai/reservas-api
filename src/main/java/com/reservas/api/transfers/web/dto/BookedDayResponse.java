package com.reservas.api.transfers.web.dto;

import java.time.LocalDate;

import com.reservas.api.transfers.domain.BookedDay;

/** A day with bookings, to mark it in the calendar of the panel. */
public record BookedDayResponse(LocalDate date, long bookings) {

    public static BookedDayResponse from(BookedDay day) {
        return new BookedDayResponse(day.date(), day.bookings());
    }
}
