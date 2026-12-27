package com.reservas.api.common.web;

/**
 * Header with a random secret the browser makes for each booking request and forgets with its answer. Sent again
 * with the same {@link IdempotencyKey}, it proves that the repeated request is from who made the first one:
 * the key alone only names the request. Optional.
 */
public final class RetrySecret {

    public static final String HEADER = "Booking-Retry-Secret";
    /** 256 random bits in hexadecimal. Anything else could be guessed. */
    public static final String FORMAT = "[0-9a-f]{64}";

    private RetrySecret() {
    }
}
