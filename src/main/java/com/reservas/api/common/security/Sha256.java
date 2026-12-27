package com.reservas.api.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fast hash to store or compare long random values. For something a person types (a password, a short code)
 * use the PasswordEncoder: a fast hash could be guessed.
 */
public final class Sha256 {

    private Sha256() {
    }

    /** 64 hexadecimal characters. */
    public static String of(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
