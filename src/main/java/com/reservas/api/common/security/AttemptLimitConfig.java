package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Limits against guessing: passwords in the panel, and booking codes and access codes on the public pages.
 * Reaching any of them blocks for 15 minutes, and never longer because of who keeps trying. The bookings per day are
 * counted in the same place.
 */
@Configuration(proxyBeanMethods = false)
public class AttemptLimitConfig {

    public static final String LOGIN_ORIGIN = "loginOriginAttemptQuota";
    public static final String LOGIN_NETWORK = "loginNetworkAttemptQuota";
    public static final String LOGIN_ACCOUNT = "loginAccountAttemptQuota";
    public static final String LOGIN_DEVICE = "loginDeviceAttemptQuota";
    public static final String PASSWORD_CHANGE = "passwordChangeAttemptQuota";
    public static final String BOOKING_LOOKUP = "bookingLookupAttemptQuota";
    public static final String ACCESS_CODE = "accessCodeAttemptQuota";

    public static final String BOOKING_NETWORK = "bookingNetworkDailyQuota";
    public static final String BOOKING_PHONE = "bookingPhoneDailyQuota";

    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final FailedAttempts attempts;
    private final Clock clock;

    public AttemptLimitConfig(FailedAttempts attempts, Clock clock) {
        this.attempts = attempts;
        this.clock = clock;
    }

    /** Per account and network: whoever insists with one account from one place. */
    @Bean(LOGIN_ORIGIN)
    AttemptQuota loginOriginAttemptQuota() {
        return quota(LOGIN_ORIGIN, 5);
    }

    /** Per company and network: one place trying many accounts. Leaves room for several people in one office. */
    @Bean(LOGIN_NETWORK)
    AttemptQuota loginNetworkAttemptQuota() {
        return quota(LOGIN_NETWORK, 20);
    }

    /**
     * Per account, from everywhere: an attack spread over many networks. High, because a stranger can use it up;
     * browsers that already logged in do not depend on it (see LoginGuard).
     */
    @Bean(LOGIN_ACCOUNT)
    AttemptQuota loginAccountAttemptQuota() {
        return quota(LOGIN_ACCOUNT, 50);
    }

    /** Per browser that already logged in to that account: its owner mistypes, a thief does not guess. */
    @Bean(LOGIN_DEVICE)
    AttemptQuota loginDeviceAttemptQuota() {
        return quota(LOGIN_DEVICE, 10);
    }

    /** Per user: an open session is no way to guess the password. */
    @Bean(PASSWORD_CHANGE)
    AttemptQuota passwordChangeAttemptQuota() {
        return quota(PASSWORD_CHANGE, 5);
    }

    /**
     * Per company and network: 10 codes that do not exist. A code has about 40 bits and only opens a public status,
     * so there is room for typing mistakes.
     */
    @Bean(BOOKING_LOOKUP)
    AttemptQuota bookingLookupAttemptQuota() {
        return quota(BOOKING_LOOKUP, 10);
    }

    /**
     * Per access code and network: 5 tries. Never the booking itself, or anyone who saw its code could keep its
     * customer out. A new access code starts from zero.
     */
    @Bean(ACCESS_CODE)
    AttemptQuota accessCodeAttemptQuota() {
        return quota(ACCESS_CODE, 5);
    }

    /** Per company and network: bookings made on the web in a day, cancelled ones included. */
    @Bean(BOOKING_NETWORK)
    DailyQuota bookingNetworkDailyQuota() {
        // It keeps the name it had when it was the only one, so the bookings of today still count.
        return new DailyQuota(attempts, clock, "bookingDailyQuota");
    }

    /** Per company and phone: the same, and also the ones the company makes for that customer. */
    @Bean(BOOKING_PHONE)
    DailyQuota bookingPhoneDailyQuota() {
        return new DailyQuota(attempts, clock, BOOKING_PHONE);
    }

    private AttemptQuota quota(String name, int maxAttempts) {
        return new AttemptQuota(attempts, clock, name, maxAttempts, WINDOW);
    }
}
