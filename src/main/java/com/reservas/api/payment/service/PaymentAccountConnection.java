package com.reservas.api.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.company.service.PaymentMethodSettings;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.core.user.service.CurrentPassword;
import com.reservas.api.payment.domain.PaymentAccount;
import com.reservas.api.payment.domain.PaymentAccountStatus;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.port.PaymentAccountProvider;
import com.reservas.api.payment.port.PaymentAccountProvider.Grant;
import com.reservas.api.payment.port.PaymentProviderException;
import com.reservas.api.payment.repository.PaymentAccountRepository;
import com.reservas.api.payment.repository.PaymentRepository;

/**
 * A company connects the account where it collects online, and disconnects it. It decides where the money goes, so both
 * take the password of the admin. Not transactional as a whole: it talks to the provider in between.
 */
@Service
public class PaymentAccountConnection {

    private static final Logger log = LoggerFactory.getLogger(PaymentAccountConnection.class);
    private static final Duration ATTEMPT_LIFE = Duration.ofMinutes(10);
    private static final int SECRET_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String START_AGAIN = "La conexión con Mercado Pago venció o se empezó en otro navegador. "
            + "Volvé a tocar «Conectar Mercado Pago».";

    private final PaymentAccountProvider provider;
    private final PaymentAccounts tokens;
    private final PaymentAccountRepository accounts;
    private final PaymentRepository payments;
    private final PaymentService paymentService;
    private final PaymentMethodSettings methods;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final CurrentPassword passwords;
    private final CurrentTenant tenant;
    private final TransactionOperations transaction;
    private final Clock clock;

    public PaymentAccountConnection(PaymentAccountProvider provider, PaymentAccounts tokens,
                                    PaymentAccountRepository accounts, PaymentRepository payments,
                                    PaymentService paymentService, PaymentMethodSettings methods,
                                    CompanyRepository companies, UserRepository users, CurrentPassword passwords,
                                    CurrentTenant tenant, TransactionOperations transaction, Clock clock) {
        this.provider = provider;
        this.tokens = tokens;
        this.accounts = accounts;
        this.payments = payments;
        this.paymentService = paymentService;
        this.methods = methods;
        this.companies = companies;
        this.users = users;
        this.passwords = passwords;
        this.tenant = tenant;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AccountView current() {
        boolean allowed = isAllowed();
        return accounts.findFirstBy().filter(account -> !account.isDisconnected())
                .map(account -> new AccountView(provider.needsAccounts(), allowed, account.getStatus(),
                        account.getExternalId(), account.getHolder(), account.isLive(), account.getConnectedAt(),
                        users.findById(account.getConnectedBy()).map(User::getName).orElse(null),
                        payments.countToAnswerFor(account.getExternalId(), LocalDate.now(clock))))
                .orElseGet(() -> new AccountView(provider.needsAccounts(), allowed, PaymentAccountStatus.DISCONNECTED,
                        null, null, true, null, null, 0));
    }

    private boolean isAllowed() {
        return companies.findById(company()).orElseThrow().isOnlinePaymentsAllowed();
    }

    /**
     * The admin is about to go to the provider.
     *
     * @param website which website of the platform they are using. It comes back with the answer and is only good to
     *                return there: it proves nothing
     */
    public StartedAttempt start(String website, @Nullable String currentPassword, Long adminId) {
        if (!provider.needsAccounts()) {
            throw new BusinessRuleException("El pago de prueba no usa una cuenta de Mercado Pago.");
        }
        if (!isAllowed()) {
            throw new BusinessRuleException("El pago online todavía no está habilitado para tu empresa.");
        }
        passwords.require(adminId, currentPassword);
        String verifier = secret();
        ConnectionAttempt attempt = new ConnectionAttempt(website + "." + secret(), verifier, company(), adminId,
                clock.instant().plus(ATTEMPT_LIFE));
        return new StartedAttempt(provider.authorizationUrl(attempt.state(), challengeOf(verifier)), attempt);
    }

    /** The website of {@link #start}, from the state that came back. */
    public static String websiteOf(String state) {
        int end = state.indexOf('.');
        return end < 0 ? "" : state.substring(0, end);
    }

    /**
     * The admin is back with the answer of the provider.
     *
     * @param attempt the one in their session, already taken out of it: it works once
     */
    public AccountView finish(@Nullable ConnectionAttempt attempt, String state, String code, Long adminId) {
        if (attempt == null || !attempt.companyId().equals(company()) || !attempt.adminId().equals(adminId)
                || !clock.instant().isBefore(attempt.expiresAt()) || !matches(attempt.state(), state)) {
            throw new BusinessRuleException(START_AGAIN);
        }
        Grant grant = provider.redeem(code, attempt.verifier());
        try {
            transaction.executeWithoutResult(status -> connect(grant, adminId));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Esa cuenta de Mercado Pago ya está conectada a otra empresa.");
        }
        log.info("Cuenta de cobro {} conectada: empresa={}, usuario={}", grant.accountId(), company(), adminId);
        return current();
    }

    private void connect(Grant grant, Long adminId) {
        companies.findByIdForUpdate(company()).orElseThrow();
        Optional<PaymentAccount> found = accounts.findForUpdate();
        if (found.filter(account -> !account.isDisconnected()
                && !account.getExternalId().equals(grant.accountId())).isPresent()) {
            throw new ConflictException("Entraste con otra cuenta de Mercado Pago. Para cambiar de cuenta, primero "
                    + "desconectá la actual.");
        }
        if (found.isEmpty()) {
            methods.keepCash(adminId);
        }
        PaymentAccount account = found.orElseGet(PaymentAccount::new);
        account.connect(grant.accountId(), grant.holder(), grant.live(), tokens.seal(grant), adminId,
                clock.instant());
        accounts.saveAndFlush(account);
    }

    /**
     * The open checkouts are closed first, so nobody pays to an account the company can no longer ask about. While
     * that happens it takes no new payments. If one of them cannot be closed, it goes on connected.
     */
    public AccountView disconnect(@Nullable String currentPassword, Long adminId) {
        passwords.require(adminId, currentPassword);
        String accountId = transaction.execute(status -> {
            PaymentAccount account = accounts.findForUpdate().filter(found -> !found.isDisconnected())
                    .orElseThrow(() -> new BusinessRuleException("No hay una cuenta conectada."));
            requireNothingToRefund(account);
            if (account.hasTokens()) {
                account.startClosing();
            }
            return account.getExternalId();
        });
        try {
            for (Long bookingId : payments.findOpenCheckouts(accountId, clock.instant())) {
                if (!paymentService.closeCheckout(bookingId)) {
                    throw new ConflictException("Hay clientes con un pago abierto o en revisión en esta cuenta. "
                            + "Probá de nuevo cuando se resuelvan o venzan.");
                }
            }
            transaction.executeWithoutResult(status -> accounts.findForUpdate().ifPresent(account -> {
                // One of those checkouts may have been paid at the last moment.
                requireNothingToRefund(account);
                account.disconnect();
            }));
        } catch (PaymentProviderException | ConflictException e) {
            transaction.executeWithoutResult(status ->
                    accounts.findForUpdate().ifPresent(PaymentAccount::stopClosing));
            throw e;
        }
        log.info("Cuenta de cobro {} desconectada: empresa={}, usuario={}", accountId, company(), adminId);
        return current();
    }

    private void requireNothingToRefund(PaymentAccount account) {
        if (payments.countByAccountIdAndStatus(account.getExternalId(), PaymentStatus.TO_REFUND) > 0) {
            throw new ConflictException("Hay pagos para devolver en esta cuenta. Devolvelos antes de desconectarla.");
        }
    }

    private Long company() {
        return tenant.companyId().orElseThrow();
    }

    private static String secret() {
        byte[] random = new byte[SECRET_BYTES];
        RANDOM.nextBytes(random);
        return base64Url(random);
    }

    /** S256 of PKCE. */
    private static String challengeOf(String verifier) {
        try {
            return base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean matches(String expected, String received) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }

    /** @param url page of the provider */
    public record StartedAttempt(String url, ConnectionAttempt attempt) {

        /** The address carries the state. */
        @Override
        public String toString() {
            return "StartedAttempt[" + attempt + "]";
        }
    }

    /**
     * @param needed       false with the simulated payments: nothing to connect
     * @param allowed      whether the platform lets this company collect online
     * @param status       DISCONNECTED also if it never had one: then the rest is empty
     * @param paidBookings bookings this account collected and may still have to refund
     */
    public record AccountView(boolean needed, boolean allowed, PaymentAccountStatus status,
                              @Nullable String accountId, @Nullable String holder, boolean live,
                              @Nullable Instant connectedAt, @Nullable String connectedBy, long paidBookings) {
    }
}
