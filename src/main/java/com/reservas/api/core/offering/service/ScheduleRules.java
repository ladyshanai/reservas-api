package com.reservas.api.core.offering.service;

import com.reservas.api.core.offering.domain.Offering;

/**
 * How each offering uses its weekly rules. The business modules know it; the core only asks, so it
 * does not depend on any module.
 */
public interface ScheduleRules {

    ScheduleKind kindOf(Offering offering);

    enum ScheduleKind {
        /** Leaves at a fixed time: each rule produces slots with seats. */
        FIXED_DEPARTURE,
        /** Only enables the day: the time is agreed per trip. */
        AGREED_TIME,
        /** Has no rules of its own: it travels on the slots of another offering. */
        SHARED
    }
}
