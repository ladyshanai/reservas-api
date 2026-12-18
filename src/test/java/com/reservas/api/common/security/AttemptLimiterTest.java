package com.reservas.api.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

/** Unit test of the attempt limiter (as configured for login), with a controlled clock. */
class AttemptLimiterTest {

    private static final String KEY = "company|1100000000";

    private final ManualClock clock = new ManualClock();
    private final AttemptLimiter limiter = new AttemptLimiter(clock, AttemptLimitConfig.LOGIN_MAX_ATTEMPTS,
            AttemptLimitConfig.BLOCK_DURATION);

    @Test
    void fourFailuresDoNotBlockButTheFifthDoes() {
        fail(4);
        assertThat(limiter.isBlocked(KEY)).isFalse();

        fail(1);
        assertThat(limiter.isBlocked(KEY)).isTrue();
    }

    @Test
    void theBlockIsLiftedAfterFifteenMinutes() {
        fail(5);

        clock.advance(AttemptLimitConfig.BLOCK_DURATION);

        assertThat(limiter.isBlocked(KEY)).isFalse();
    }

    @Test
    void aSuccessfulLoginResetsTheCounter() {
        fail(4);
        limiter.recordSuccess(KEY);
        fail(4);

        assertThat(limiter.isBlocked(KEY)).isFalse();
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(KEY);
        }
    }

    private static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-12-10T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
