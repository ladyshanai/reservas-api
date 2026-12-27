package com.reservas.api.common.calendar;

/** State of a day in a public booking calendar. Days without service are simply not listed. */
public enum DayAvailability {
    /** The service runs that day and still takes bookings. */
    AVAILABLE,
    /** The service runs that day but has no room left. */
    FULL,
    /** The company closed that day (a blocked period). Why is never told. */
    CLOSED
}
