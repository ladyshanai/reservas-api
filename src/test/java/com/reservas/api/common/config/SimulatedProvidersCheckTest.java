package com.reservas.api.common.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Simulated payments and messages never reach customers. */
class SimulatedProvidersCheckTest {

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "http://127.0.0.1:5173"})
    void developmentCanUseThem(String publicUrl) {
        assertThatCode(() -> check(publicUrl, "simulated", "simulated")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({"simulated, twilio, PAYMENTS_PROVIDER", "mercadopago, simulated, NOTIFICATIONS_PROVIDER"})
    void aPublishedWebDoesNotStartWithThem(String payments, String notifications, String variable) {
        assertThatThrownBy(() -> check("https://reservas.example.com", payments, notifications))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(variable + "=simulated");
    }

    @Test
    void anAddressWithoutProtocolCountsAsPublished() {
        assertThatThrownBy(() -> check("reservas.example.com", "simulated", "simulated"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aPublishedWebStartsWithRealProviders() {
        assertThatCode(() -> check("https://reservas.example.com", "mercadopago", "twilio"))
                .doesNotThrowAnyException();
    }

    @Test
    void aPublishedWebStartsWithoutMessages() {
        assertThatCode(() -> check("https://reservas.example.com", "mercadopago", "none"))
                .doesNotThrowAnyException();
    }

    private static void check(String publicUrl, String payments, String notifications) {
        new SimulatedProvidersCheck(URI.create(publicUrl), payments, notifications);
    }
}
