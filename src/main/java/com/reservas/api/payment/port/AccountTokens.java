package com.reservas.api.payment.port;

import org.springframework.lang.Nullable;

/** What an adapter needs to act on the account of the current company. */
public interface AccountTokens {

    /** The account that takes new payments. */
    AccountToken forNewPayment();

    /**
     * To ask about a payment already started, with the account that collects it and no other.
     *
     * @throws PaymentAccountUnavailableException if that account is not connected any more
     */
    AccountToken forPaymentOf(@Nullable String accountId);

    /**
     * The provider refused that token: another one for the same account.
     *
     * @throws PaymentAccountUnavailableException if the company took the permissions back
     */
    AccountToken replacing(AccountToken refused);

    record AccountToken(String accountId, String value) {

        /** Keeps the token out of logs. */
        @Override
        public String toString() {
            return "AccountToken[accountId=" + accountId + "]";
        }
    }
}
