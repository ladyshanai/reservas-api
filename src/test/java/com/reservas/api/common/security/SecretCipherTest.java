package com.reservas.api.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.reservas.api.common.security.SecretCipher.UnreadableSecretException;

/** Secrets that are stored and read again. */
class SecretCipherTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String OTHER_KEY = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    private final SecretCipher cipher = new SecretCipher(KEY);

    @Test
    void readsBackWhatItSealedAndNeverTheSameWayTwice() {
        String sealed = cipher.seal("APP_USR-1", "a|1");

        assertThat(cipher.open(sealed, "a|1")).isEqualTo("APP_USR-1");
        assertThat(sealed).doesNotContain("APP_USR").isNotEqualTo(cipher.seal("APP_USR-1", "a|1"));
    }

    @Test
    void anotherPurposeAnotherKeyOrAChangeMakeItUnreadable() {
        String sealed = cipher.seal("APP_USR-1", "a|1");
        String altered = (sealed.charAt(0) == 'A' ? 'B' : 'A') + sealed.substring(1);

        assertThatThrownBy(() -> cipher.open(sealed, "a|2")).isInstanceOf(UnreadableSecretException.class);
        assertThatThrownBy(() -> cipher.open(altered, "a|1")).isInstanceOf(UnreadableSecretException.class);
        assertThatThrownBy(() -> new SecretCipher(OTHER_KEY).open(sealed, "a|1"))
                .isInstanceOf(UnreadableSecretException.class);
        for (String garbage : new String[] {"", "AAAA", "no es base64"}) {
            assertThatThrownBy(() -> cipher.open(garbage, "a|1")).isInstanceOf(UnreadableSecretException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"corta", "MDEyMzQ1Njc4OWFiY2RlZg=="})
    void aWeakKeyStopsTheStartWithoutRepeatingIt(String key) {
        assertThatThrownBy(() -> new SecretCipher(key)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ENCRYPTION_KEY").hasMessageNotContaining(key).hasNoCause();
    }
}
