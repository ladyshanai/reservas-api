package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Blocks a key (e.g. a phone at login, an IP when looking up bookings) after several failures
 * within a time window. In memory: enough for a single server instance.
 * Instances are declared in {@link AttemptLimitConfig}.
 */
public class AttemptLimiter {

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int maxAttempts;
    private final Duration blockDuration;

    public AttemptLimiter(Clock clock, int maxAttempts, Duration blockDuration) {
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.blockDuration = blockDuration;
    }

    public boolean isBlocked(String key) {
        Attempts current = attempts.get(key);
        if (current == null) {
            return false;
        }
        if (current.expired(clock.instant())) {
            attempts.remove(key);
            return false;
        }
        return current.count() >= maxAttempts;
    }

    public void recordFailure(String key) {
        Instant now = clock.instant();
        attempts.compute(key, (k, previous) -> previous == null || previous.expired(now)
                ? new Attempts(1, now.plus(blockDuration))
                : new Attempts(previous.count() + 1, now.plus(blockDuration)));
    }

    public void recordSuccess(String key) {
        attempts.remove(key);
    }

    private record Attempts(int count, Instant expiresAt) {
        boolean expired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
