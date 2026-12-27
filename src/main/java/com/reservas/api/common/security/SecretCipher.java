package com.reservas.api.common.security;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Encrypts the secrets that have to be read again (AES-256-GCM). The key is only in the configuration of the server:
 * whoever gets the database, or a copy of it, cannot read them.
 * Each secret is tied to what it is for (its "purpose"), so moved to another row it cannot be read either.
 */
@Component
public class SecretCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Null if the server has none: nothing in use needs it. */
    private final @Nullable SecretKeySpec key;

    public SecretCipher(@Value("${app.encryption-key}") String base64Key) {
        this.key = base64Key.isBlank() ? null : new SecretKeySpec(decodeKey(base64Key.strip()), "AES");
    }

    private static byte[] decodeKey(String base64Key) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64Key);
            if (bytes.length == KEY_BYTES) {
                return bytes;
            }
        } catch (IllegalArgumentException e) {
            // Without its cause, which could repeat a part of the key.
        }
        throw new IllegalStateException("APP_ENCRYPTION_KEY tiene que ser una clave de 32 bytes en Base64.");
    }

    public boolean hasKey() {
        return key != null;
    }

    public String seal(String secret, String purpose) {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        try {
            byte[] sealed = cipher(Cipher.ENCRYPT_MODE, nonce, purpose)
                    .doFinal(secret.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(nonce.length + sealed.length).put(nonce).put(sealed).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @throws UnreadableSecretException if it was sealed with another key or for another purpose, or was altered */
    public String open(String sealed, String purpose) {
        try {
            byte[] bytes = Base64.getDecoder().decode(sealed);
            byte[] nonce = new byte[NONCE_BYTES];
            ByteBuffer buffer = ByteBuffer.wrap(bytes).get(nonce);
            byte[] rest = new byte[buffer.remaining()];
            buffer.get(rest);
            return new String(cipher(Cipher.DECRYPT_MODE, nonce, purpose).doFinal(rest), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException | BufferUnderflowException e) {
            throw new UnreadableSecretException(e);
        }
    }

    private Cipher cipher(int mode, byte[] nonce, String purpose) throws GeneralSecurityException {
        if (key == null) {
            throw new IllegalStateException("Falta APP_ENCRYPTION_KEY.");
        }
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(purpose.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    public static class UnreadableSecretException extends RuntimeException {

        UnreadableSecretException(Throwable cause) {
            super("No se pudo leer un secreto guardado: ¿cambió APP_ENCRYPTION_KEY?", cause);
        }
    }
}
