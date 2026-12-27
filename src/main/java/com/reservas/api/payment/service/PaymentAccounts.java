package com.reservas.api.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.security.SecretCipher;
import com.reservas.api.common.security.SecretCipher.UnreadableSecretException;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.service.OnlineCollection;
import com.reservas.api.payment.domain.PaymentAccount;
import com.reservas.api.payment.domain.PaymentAccount.SealedTokens;
import com.reservas.api.payment.domain.PaymentAccountStatus;
import com.reservas.api.payment.port.AccountTokens;
import com.reservas.api.payment.port.PaymentAccountProvider;
import com.reservas.api.payment.port.PaymentAccountProvider.Grant;
import com.reservas.api.payment.port.PaymentAccountProvider.GrantRejectedException;
import com.reservas.api.payment.port.PaymentAccountUnavailableException;
import com.reservas.api.payment.port.PaymentProviderException;
import com.reservas.api.payment.repository.PaymentAccountRepository;

/**
 * The account of the current company at the provider and its tokens, the only place where they are encrypted and read.
 * Not transactional as a whole: it renews them over the network, between short transactions.
 */
@Service
public class PaymentAccounts implements AccountTokens, OnlineCollection {

    private static final Logger log = LoggerFactory.getLogger(PaymentAccounts.class);
    /** Longer than any answer of the provider: after this, whoever was renewing is gone. */
    private static final Duration RENEWAL = Duration.ofMinutes(2);

    private final PaymentAccountRepository accounts;
    private final PaymentAccountProvider provider;
    private final SecretCipher cipher;
    private final CurrentTenant tenant;
    private final TransactionOperations transaction;
    private final Clock clock;

    public PaymentAccounts(PaymentAccountRepository accounts, PaymentAccountProvider provider, SecretCipher cipher,
                           CurrentTenant tenant, TransactionOperations transaction, Clock clock) {
        this.accounts = accounts;
        this.provider = provider;
        this.cipher = cipher;
        this.tenant = tenant;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isReady() {
        return !provider.needsAccounts() || accounts.findFirstBy().filter(PaymentAccount::isConnected).isPresent();
    }

    /** Whether its company has to connect it again to go on collecting. */
    @Transactional(readOnly = true)
    public boolean needsReconnection() {
        return accounts.findFirstBy().filter(account -> account.getStatus() == PaymentAccountStatus.RECONNECT)
                .isPresent();
    }

    /** The account that can be asked about its payments now. */
    @Transactional(readOnly = true)
    public Optional<String> reachableId() {
        return accounts.findFirstBy().filter(PaymentAccount::hasTokens).map(PaymentAccount::getExternalId);
    }

    @Override
    public AccountToken forNewPayment() {
        return read(PaymentAccount::isConnected);
    }

    @Override
    public AccountToken forPaymentOf(@Nullable String accountId) {
        return read(account -> account.hasTokens() && account.getExternalId().equals(accountId));
    }

    private AccountToken read(Predicate<PaymentAccount> wanted) {
        return readable(() -> accounts.findFirstBy().filter(wanted).map(this::tokenOf)
                .orElseThrow(PaymentAccountUnavailableException::new));
    }

    @Override
    public AccountToken replacing(AccountToken refused) {
        return renew(refused.accountId(), current -> !current.equals(refused));
    }

    /** Before they expire. Nothing happens if someone else renewed them after that moment. */
    void renewIfExpiringBefore(Instant limit) {
        accounts.findFirstBy().filter(account -> account.hasTokens() && account.getExpiresAt().isBefore(limit))
                .ifPresent(account -> renew(account.getExternalId(), current -> false));
    }

    /** @param isGood tells that the current token already is a new one */
    private AccountToken renew(String accountId, Predicate<AccountToken> isGood) {
        Renewal renewal = readable(() -> transaction.execute(status -> startRenewal(accountId, isGood)));
        if (renewal.token() != null) {
            return renewal.token();
        }
        Grant grant;
        try {
            grant = provider.renew(renewal.refreshToken());
        } catch (GrantRejectedException e) {
            finish(renewal, PaymentAccount::loseAccess);
            log.warn("La cuenta de cobro de la empresa {} perdió sus permisos: hay que reconectarla.", company());
            throw new PaymentAccountUnavailableException();
        } catch (RuntimeException e) {
            finish(renewal, PaymentAccount::stopRenewal);
            throw e;
        }
        finish(renewal, account -> account.renew(seal(grant)));
        log.info("Permisos de la cuenta de cobro de la empresa {} renovados.", company());
        return new AccountToken(accountId, grant.accessToken());
    }

    private Renewal startRenewal(String accountId, Predicate<AccountToken> isGood) {
        PaymentAccount account = accounts.findForUpdate()
                .filter(found -> found.hasTokens() && found.getExternalId().equals(accountId))
                .orElseThrow(PaymentAccountUnavailableException::new);
        AccountToken current = tokenOf(account);
        if (isGood.test(current)) {
            return new Renewal(current, null, null);
        }
        Instant now = clock.instant();
        if (!account.canStartRenewal(now)) {
            throw new PaymentProviderException(new IllegalStateException("Ya se están renovando los permisos."));
        }
        account.startRenewal(now.plus(RENEWAL));
        return new Renewal(null, cipher.open(account.getRefreshToken(), purpose("refresh")),
                account.getRefreshToken());
    }

    /** Unless the company connected it again meanwhile: those permissions are newer. */
    private void finish(Renewal renewal, Consumer<PaymentAccount> change) {
        transaction.executeWithoutResult(status -> accounts.findForUpdate()
                .filter(account -> renewal.sealedRefreshToken().equals(account.getRefreshToken()))
                .ifPresent(change));
    }

    /** Another key in the configuration leaves the stored tokens unreadable for good. */
    private <T> T readable(Supplier<T> action) {
        try {
            return action.get();
        } catch (UnreadableSecretException e) {
            log.error("Empresa {}: {}", company(), e.getMessage());
            transaction.executeWithoutResult(status -> accounts.findForUpdate().ifPresent(PaymentAccount::loseAccess));
            throw new PaymentAccountUnavailableException();
        }
    }

    SealedTokens seal(Grant grant) {
        return new SealedTokens(cipher.seal(grant.accessToken(), purpose("access")),
                cipher.seal(grant.refreshToken(), purpose("refresh")), grant.expiresAt());
    }

    /** Inside a transaction: the account stays connected until it ends. */
    void holdConnected(String accountId) {
        accounts.findForUpdate().filter(account -> account.isConnected() && account.getExternalId().equals(accountId))
                .orElseThrow(PaymentAccountUnavailableException::new);
    }

    private AccountToken tokenOf(PaymentAccount account) {
        return new AccountToken(account.getExternalId(), cipher.open(account.getAccessToken(), purpose("access")));
    }

    /** The tokens of a company are unreadable in the row of another. */
    private String purpose(String token) {
        return "payment-account|" + company() + "|" + token;
    }

    private Long company() {
        return tenant.companyId().orElseThrow();
    }

    /**
     * @param token              set if there was nothing to renew
     * @param sealedRefreshToken tells whether the row still has the token being renewed
     */
    private record Renewal(@Nullable AccountToken token, @Nullable String refreshToken,
                           @Nullable String sealedRefreshToken) {
    }
}
