package com.reservas.api.core.bookingaccess.domain;

import java.security.SecureRandom;
import java.util.Base64;

/** Private key of a browser: 256 random bits. Only its hash is stored, and only its cookie carries it. */
public final class BrowserKey {

    private static final int BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private BrowserKey() {
    }

    public static String random() {
        byte[] key = new byte[BYTES];
        RANDOM.nextBytes(key);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }
}
