package com.reservas.api.payment.port;

import java.time.Instant;

import org.springframework.lang.Nullable;

/**
 * Port to connect the account of a company at the payment provider: its owner accepts on the provider's own page, and
 * this app gets permissions to collect there, never the password. Over the network, so never inside a transaction.
 */
public interface PaymentAccountProvider {

    /** Whether companies need an account of their own. Not with the simulated payments. */
    boolean needsAccounts();

    /**
     * Page of the provider where the owner of the account accepts.
     *
     * @param state     comes back with the answer, to tell which attempt it belongs to
     * @param challenge fingerprint of the verifier that {@link #redeem} will need (PKCE)
     */
    String authorizationUrl(String state, String challenge);

    /** Trades the answer of the provider for the permissions. */
    Grant redeem(String code, String verifier);

    /**
     * New permissions in place of the ones about to expire. The refresh token works only once.
     *
     * @throws GrantRejectedException if the owner took them back, or they expired
     */
    Grant renew(String refreshToken);

    /**
     * @param accountId the account at the provider
     * @param holder    how its owner recognizes it; null if the provider did not tell
     * @param live      false for a test account
     */
    record Grant(String accountId, @Nullable String holder, boolean live, String accessToken, String refreshToken,
                 Instant expiresAt) {

        /** Keeps the tokens out of logs. */
        @Override
        public String toString() {
            return "Grant[accountId=" + accountId + ", expiresAt=" + expiresAt + "]";
        }
    }

    /** The provider answered that those permissions are good for nothing. */
    class GrantRejectedException extends RuntimeException {
    }
}
