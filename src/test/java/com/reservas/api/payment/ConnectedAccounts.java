package com.reservas.api.payment;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;

import com.reservas.api.common.security.SecretCipher;
import com.reservas.api.payment.MercadoPagoStub.Tokens;

/** Companies with their Mercado Pago account already connected (see PaymentAccountTest for how they connect it). */
@TestComponent
class ConnectedAccounts {

    /** The key and the credentials every test with Mercado Pago needs. */
    static void configure(DynamicPropertyRegistry registry, MercadoPagoStub mercadoPago) {
        registry.add("app.payments.mercadopago.api-url", mercadoPago::url);
        registry.add("app.payments.mercadopago.client-id", () -> MercadoPagoStub.CLIENT_ID);
        registry.add("app.payments.mercadopago.client-secret", () -> MercadoPagoStub.CLIENT_SECRET);
        registry.add("app.encryption-key", () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
    }

    private final SecretCipher cipher;
    private final JdbcTemplate jdbc;

    ConnectedAccounts(SecretCipher cipher, JdbcTemplate jdbc) {
        this.cipher = cipher;
        this.jdbc = jdbc;
    }

    static String newAccount() {
        return String.valueOf(ThreadLocalRandom.current().nextLong(1_000_000_000L, 10_000_000_000L));
    }

    /** Returns the account at Mercado Pago. */
    String connect(MercadoPagoStub mercadoPago, Long companyId, Long adminId) {
        String account = newAccount();
        Tokens tokens = mercadoPago.tokensOf(account);
        String purpose = "payment-account|" + companyId + "|";
        jdbc.update("""
                INSERT INTO payment_account (company_id, external_id, live, status, access_token, refresh_token,
                    expires_at, connected_by, connected_at)
                VALUES (?, ?, TRUE, 'CONNECTED', ?, ?, now() + interval '180 days', ?, now())""", companyId, account,
                cipher.seal(tokens.access(), purpose + "access"), cipher.seal(tokens.refresh(), purpose + "refresh"),
                adminId);
        return account;
    }
}
