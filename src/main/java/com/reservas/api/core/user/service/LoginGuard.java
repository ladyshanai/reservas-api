package com.reservas.api.core.user.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptQuota;

/**
 * Limits of the login (numbers in AttemptLimitConfig). A browser that already logged in to the account has its own,
 * so nobody else can use it up. Any other falls under three at once: the account from that network, that network,
 * and the account from everywhere. Accounts that do not exist are limited the same, so the limit tells nothing.
 */
@Component
class LoginGuard {

    private final AttemptQuota perOrigin;
    private final AttemptQuota perNetwork;
    private final AttemptQuota perAccount;
    private final AttemptQuota perDevice;

    LoginGuard(@Qualifier(AttemptLimitConfig.LOGIN_ORIGIN) AttemptQuota perOrigin,
               @Qualifier(AttemptLimitConfig.LOGIN_NETWORK) AttemptQuota perNetwork,
               @Qualifier(AttemptLimitConfig.LOGIN_ACCOUNT) AttemptQuota perAccount,
               @Qualifier(AttemptLimitConfig.LOGIN_DEVICE) AttemptQuota perDevice) {
        this.perOrigin = perOrigin;
        this.perNetwork = perNetwork;
        this.perAccount = perAccount;
        this.perDevice = perDevice;
    }

    /**
     * Takes one attempt from every limit it falls under, or from none if one of them is used up. The network goes
     * first: once it is blocked, trying other phones writes nothing.
     *
     * @param companyId null if there is no such company
     * @param deviceId  of a browser that already logged in to this account (see LoginDevices), or null
     */
    Attempt begin(@Nullable Long companyId, String phone, String network, @Nullable String deviceId) {
        String account = companyId + "|" + phone;
        if (deviceId != null) {
            return new Attempt().takeOwn(perDevice, account + "|" + deviceId);
        }
        return new Attempt()
                .take(perNetwork, companyId + "|" + network)
                .takeOwn(perOrigin, account + "|" + network)
                .take(perAccount, account);
    }

    /** An attempt already counted as a failure, until it succeeds. */
    static final class Attempt {

        private final List<Taken> shared = new ArrayList<>();
        private Taken own;

        private Attempt take(AttemptQuota quota, String key) {
            shared.add(takeOrGiveUp(quota, key));
            return this;
        }

        /** The one that only counts whoever is typing. */
        private Attempt takeOwn(AttemptQuota quota, String key) {
            own = takeOrGiveUp(quota, key);
            return this;
        }

        private Taken takeOrGiveUp(AttemptQuota quota, String key) {
            if (!quota.take(key)) {
                giveBackAll();
                throw new TooManyAttemptsException();
            }
            return new Taken(quota, key);
        }

        private void giveBackAll() {
            shared.forEach(Taken::giveBack);
            if (own != null) {
                own.giveBack();
            }
        }

        /**
         * The right password clears the failures of whoever typed it. The wider limits only get this attempt back:
         * having one account is no way to keep guessing others.
         */
        void succeeded() {
            own.quota().reset(own.key());
            shared.forEach(Taken::giveBack);
        }
    }

    private record Taken(AttemptQuota quota, String key) {
        void giveBack() {
            quota.giveBack(key);
        }
    }
}
