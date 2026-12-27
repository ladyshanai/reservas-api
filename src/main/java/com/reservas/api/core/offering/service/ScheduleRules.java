package com.reservas.api.core.offering.service;

import java.util.Optional;

import com.reservas.api.core.offering.domain.Offering;

/**
 * How each offering uses its weekly rules. The business modules know it; the core only asks, so it
 * does not depend on any module.
 */
public interface ScheduleRules {

    ScheduleKind kindOf(Offering offering);

    /** Code of the offering whose departures this one can travel on, if the company wants; empty if it never does. */
    Optional<String> baseCodeOf(Offering offering);

    enum ScheduleKind {
        /** Leaves at a fixed time: each rule produces slots with seats. */
        FIXED_DEPARTURE,
        /** Leaves at a fixed time too, but takes no passengers: its slots have no seats. */
        CARGO_DEPARTURE,
        /** Only enables the day: the time is agreed per trip. */
        AGREED_TIME,
        /** Has no rules of its own: it travels on the slots of another offering. */
        SHARED;

        public boolean hasDepartures() {
            return this == FIXED_DEPARTURE || this == CARGO_DEPARTURE;
        }
    }
}
