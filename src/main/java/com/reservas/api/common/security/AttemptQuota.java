package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * A number of attempts per key within a time window, kept in the database: neither a restart nor another instance
 * forgets them. An attempt is taken before knowing how it ends, so many at once never get more than the limit; one
 * that turns out fine can be given back. Instances are declared in {@link AttemptLimitConfig}.
 * Do not take one inside a transaction that may fail: it would be undone with it.
 */
public class AttemptQuota {

    private final FailedAttempts attempts;
    private final Clock clock;
    private final String name;
    private final int maxAttempts;
    private final Duration window;

    /** @param name tells the keys of this quota from those of the others */
    public AttemptQuota(FailedAttempts attempts, Clock clock, String name, int maxAttempts, Duration window) {
        this.attempts = attempts;
        this.clock = clock;
        this.name = name;
        this.maxAttempts = maxAttempts;
        this.window = window;
    }

    /** Takes one attempt. False if none are left: then nothing may be compared nor looked up. */
    public boolean take(String key) {
        Instant now = clock.instant();
        return attempts.addUpTo(maxAttempts, hash(key), now, now.plus(window));
    }

    /** Returns the attempt just taken, and only that one: the failures before it still count. */
    public void giveBack(String key) {
        attempts.subtractOne(hash(key), clock.instant());
    }

    /** Forgets every attempt of that key. */
    public void reset(String key) {
        attempts.delete(hash(key));
    }

    private String hash(String key) {
        return Sha256.of(name + "|" + key);
    }
}
