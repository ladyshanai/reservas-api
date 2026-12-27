package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A number of uses per key and calendar day, kept in the database like {@link AttemptQuota}. Unlike it, take one
 * inside the transaction of what it counts: if that fails, the use is undone with it, and requests at once with the
 * same key wait their turn.
 */
public class DailyQuota {

    private final FailedAttempts attempts;
    private final Clock clock;
    private final String name;

    /** @param name tells the keys of this quota from those of the others */
    public DailyQuota(FailedAttempts attempts, Clock clock, String name) {
        this.attempts = attempts;
        this.clock = clock;
        this.name = name;
    }

    /** False if the key already had that many today. Each company sets its own number. */
    public boolean take(String key, int maxPerDay) {
        Instant now = clock.instant();
        Instant endOfDay = LocalDate.ofInstant(now, clock.getZone()).plusDays(1).atStartOfDay(clock.getZone())
                .toInstant();
        return attempts.addUpTo(maxPerDay, Sha256.of(name + "|" + key), now, endOfDay);
    }
}
