package com.reservas.api.payment.service;

import java.io.Serializable;
import java.time.Instant;

/**
 * An admin went to the provider to accept. It lives in their session, so only that browser can finish it: whoever makes
 * another person accept gets nothing.
 */
public record ConnectionAttempt(String state, String verifier, Long companyId, Long adminId, Instant expiresAt)
        implements Serializable {

    /** Keeps both secrets out of logs. */
    @Override
    public String toString() {
        return "ConnectionAttempt[companyId=" + companyId + ", adminId=" + adminId + "]";
    }
}
