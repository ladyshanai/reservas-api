package com.reservas.api.core.user.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import com.reservas.api.core.user.domain.User;

/**
 * Recognizes a browser that already logged in to an account, so an attack from elsewhere cannot keep its owner out
 * (see LoginGuard). It opens nothing: the password is still needed.
 * Nothing is stored. The mark is signed with the password hash of the account, so changing the password voids all
 * of them.
 */
@Component
public class LoginDevices {

    public static final Duration LIFE = Duration.ofDays(90);

    private static final String ALGORITHM = "HmacSHA256";
    private static final int ID_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final Clock clock;

    public LoginDevices(Clock clock) {
        this.clock = clock;
    }

    /** "id.expiry.signature" */
    String markFor(User user) {
        byte[] id = new byte[ID_BYTES];
        RANDOM.nextBytes(id);
        String signed = ENCODER.encodeToString(id) + "." + clock.instant().plus(LIFE).getEpochSecond();
        return signed + "." + sign(signed, user);
    }

    /** The id of the browser, if that mark was made for this account and is still good. */
    Optional<String> recognize(@Nullable String mark, User user) {
        String[] parts = mark == null ? new String[0] : mark.split("\\.", -1);
        if (parts.length != 3 || !matches(sign(parts[0] + "." + parts[1], user), parts[2])) {
            return Optional.empty();
        }
        // Only read once the signature proves that we wrote it.
        Instant expiry = Instant.ofEpochSecond(Long.parseLong(parts[1]));
        return clock.instant().isBefore(expiry) ? Optional.of(parts[0]) : Optional.empty();
    }

    private static String sign(String text, User user) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(user.getPasswordHash().getBytes(StandardCharsets.UTF_8), ALGORITHM));
            String message = "login-device|%d|%d|%s".formatted(user.getCompanyId(), user.getId(), text);
            return ENCODER.encodeToString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean matches(String expected, String received) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }
}
