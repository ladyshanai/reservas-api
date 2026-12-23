package com.reservas.api.payment.adapter.mercadopago;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Checks that a notice really comes from Mercado Pago: header "x-signature: ts=...,v1=..." is an HMAC-SHA256,
 * with the secret of the application, over the order id, the request id and the time.
 * An old notice sent again does no harm, because notices only make us ask for the current state.
 */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
class MercadoPagoSignature {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec secret;

    MercadoPagoSignature(@Value("${app.payments.mercadopago.webhook-secret}") String webhookSecret) {
        if (webhookSecret.isBlank()) {
            throw new IllegalStateException("Falta MP_WEBHOOK_SECRET para validar los avisos de Mercado Pago.");
        }
        this.secret = new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    boolean isValid(@Nullable String signature, @Nullable String requestId, String dataId) {
        String time = part(signature, "ts");
        String received = part(signature, "v1");
        if (time == null || received == null) {
            return false;
        }
        String signed = "id:" + dataId.toLowerCase(Locale.ROOT) + ";"
                + (requestId == null ? "" : "request-id:" + requestId + ";")
                + "ts:" + time + ";";
        // Compared in constant time, so the answer does not leak how much of it was right.
        return MessageDigest.isEqual(hmac(signed).getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }

    private String hmac(String text) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secret);
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static @Nullable String part(@Nullable String signature, String name) {
        if (signature == null) {
            return null;
        }
        for (String part : signature.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2 && pair[0].equals(name)) {
                return pair[1];
            }
        }
        return null;
    }
}
