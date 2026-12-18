package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Limits against guessing: passwords at login and booking codes in the public lookup. */
@Configuration(proxyBeanMethods = false)
public class AttemptLimitConfig {

    public static final String LOGIN = "loginAttemptLimiter";
    public static final String BOOKING_LOOKUP = "bookingLookupAttemptLimiter";

    static final int LOGIN_MAX_ATTEMPTS = 5;
    static final int BOOKING_LOOKUP_MAX_ATTEMPTS = 10;
    static final Duration BLOCK_DURATION = Duration.ofMinutes(15);

    /** Per company and phone: 5 wrong passwords block that account for 15 minutes. */
    @Bean(LOGIN)
    AttemptLimiter loginAttemptLimiter(Clock clock) {
        return new AttemptLimiter(clock, LOGIN_MAX_ATTEMPTS, BLOCK_DURATION);
    }

    /** Per company and IP: 10 failed lookups block that IP for 15 minutes (codes cannot be tried one by one). */
    @Bean(BOOKING_LOOKUP)
    AttemptLimiter bookingLookupAttemptLimiter(Clock clock) {
        return new AttemptLimiter(clock, BOOKING_LOOKUP_MAX_ATTEMPTS, BLOCK_DURATION);
    }
}
