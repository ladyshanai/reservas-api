package com.reservas.api.payment.adapter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.reservas.api.payment.port.PaymentAccountProvider;

/** The simulated payments collect nothing, so every company can use them without an account. */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "simulated")
public class SimulatedPaymentAccounts implements PaymentAccountProvider {

    @Override
    public boolean needsAccounts() {
        return false;
    }

    @Override
    public String authorizationUrl(String state, String challenge) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Grant redeem(String code, String verifier) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Grant renew(String refreshToken) {
        throw new UnsupportedOperationException();
    }
}
