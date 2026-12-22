package com.reservas.api.transfers.domain;

import java.time.LocalDate;

/** How many bookings a day has. */
public record BookedDay(LocalDate date, long bookings) {
}
