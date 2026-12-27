package com.reservas.api.core.booking.domain;

import java.security.SecureRandom;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Code that identifies a booking. It is not a secret: alone it only shows the status (see BookingLookup).
 * 8 characters from an alphabet without look-alikes (no 0/O, 1/I/L): about 40 bits of randomness.
 */
public final class BookingCode {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final int LENGTH = 8;
    private static final Pattern VALID = Pattern.compile("^[" + ALPHABET + "]{" + LENGTH + "}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingCode() {
    }

    public static String random() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** Accepts what a person types ("k7mq-3xpa", "K7MQ 3XPA"); empty when it cannot be a code. */
    public static Optional<String> normalize(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String code = input.replaceAll("[\\s-]", "").toUpperCase();
        return VALID.matcher(code).matches() ? Optional.of(code) : Optional.empty();
    }
}
