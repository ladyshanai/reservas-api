package com.reservas.api.transfers.doortodoor.domain;

import java.time.LocalDate;

/** How many bookings a day has. */
public record BookedDay(LocalDate date, long bookings) {
}
