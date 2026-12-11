package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Blocks login for a phone within a company after several failed attempts.
 * In memory: enough for a single server instance.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_ATTEMPTS = 5;
    static final Duration BLOCK_DURATION = Duration.ofMinutes(15);

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    /** Clock of the app (TimeConfig); tests pass a fixed one. */
    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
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
        return current.count() >= MAX_ATTEMPTS;
    }

    public void recordFailure(String key) {
        Instant now = clock.instant();
        attempts.compute(key, (k, previous) -> previous == null || previous.expired(now)
                ? new Attempts(1, now.plus(BLOCK_DURATION))
                : new Attempts(previous.count() + 1, now.plus(BLOCK_DURATION)));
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
