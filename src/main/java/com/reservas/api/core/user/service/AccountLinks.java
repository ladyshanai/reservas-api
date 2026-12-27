package com.reservas.api.core.user.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.security.ActiveSessions;
import com.reservas.api.common.security.Sha256;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.AccountLink;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.AccountLinkRepository;
import com.reservas.api.core.user.repository.UserRepository;

/**
 * Links with which the staff of the current company choose their password: for whoever is invited, and for whoever
 * forgot it. The company hands them over itself. Neither the key nor the link goes to the log.
 */
@Service
public class AccountLinks {

    private static final Logger log = LoggerFactory.getLogger(AccountLinks.class);
    private static final Duration LIFE = Duration.ofHours(48);
    /** Page of the web that reads the key. After the "#", so browsers never send it to a server. */
    private static final String PAGE = "/admin/acceso#clave=";
    private static final String NOT_USABLE =
            "Este enlace venció o ya se usó. Pedile otro a quien administra tu empresa.";
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountLinkRepository links;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final CurrentTenant tenant;
    private final CompanyAddress addresses;
    private final NewPassword newPasswords;
    private final ActiveSessions sessions;
    private final TransactionOperations transaction;
    private final Clock clock;

    public AccountLinks(AccountLinkRepository links, UserRepository users, CompanyRepository companies,
                        CurrentTenant tenant, CompanyAddress addresses, NewPassword newPasswords,
                        ActiveSessions sessions, TransactionOperations transaction, Clock clock) {
        this.links = links;
        this.users = users;
        this.companies = companies;
        this.tenant = tenant;
        this.addresses = addresses;
        this.newPasswords = newPasswords;
        this.sessions = sessions;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * A new link for that account; the one it had stops working. Call it inside a transaction.
     *
     * @param createdBy null if it is whoever runs the platform
     */
    public IssuedLink issue(User user, @Nullable Long createdBy) {
        byte[] random = new byte[KEY_BYTES];
        RANDOM.nextBytes(random);
        String key = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(LIFE);

        AccountLink link = links.findByUserId(user.getId()).orElseGet(() -> new AccountLink(user.getId()));
        link.renew(Sha256.of(key), now, expiresAt, createdBy);
        links.save(link);
        log.info("Enlace de acceso generado: empresa={}, usuario={}, por={}", user.getCompanyId(), user.getId(),
                createdBy);
        String slug = companies.findById(tenant.companyId().orElseThrow()).orElseThrow().getSlug();
        return new IssuedLink(addresses.webOf(slug) + PAGE + key, expiresAt);
    }

    /** The link of someone who no longer works there must not come back to life with their account. */
    void discard(Long userId) {
        links.findByUserId(userId).ifPresent(links::delete);
    }

    /** The account a link is for, so its owner sees with which phone they will log in. */
    public LinkOwner ownerOf(String key) {
        return transaction.execute(status -> {
            User user = usable(links.findByKeyHash(Sha256.of(key)));
            return new LinkOwner(user.getName(), user.getPhone());
        });
    }

    /** Sets the password and closes every session of the account: they were opened with the old one. */
    public void choosePassword(String key, String newPassword) {
        String keyHash = Sha256.of(key);
        // Hashing takes a while: not for a key that is good for nothing, nor with the row taken.
        ownerOf(key);
        String passwordHash = newPasswords.hash(newPassword);
        Long userId = transaction.execute(status -> {
            Optional<AccountLink> link = links.findByKeyHashForUpdate(keyHash);
            User user = usable(link);
            user.changePassword(passwordHash);
            link.orElseThrow().use(clock.instant());
            return user.getId();
        });
        sessions.closeAll(userId);
        log.info("Contraseña elegida con un enlace: usuario={}", userId);
    }

    private User usable(Optional<AccountLink> link) {
        return link.filter(found -> found.isUsable(clock.instant()))
                .flatMap(found -> users.findById(found.getUserId()))
                .filter(User::isActive)
                .orElseThrow(() -> new NotFoundException(NOT_USABLE));
    }

    /** @param url the only copy of the key */
    public record IssuedLink(String url, Instant expiresAt) {

        /** Keeps the key out of logs. */
        @Override
        public String toString() {
            return "IssuedLink[expiresAt=" + expiresAt + "]";
        }
    }

    public record LinkOwner(String name, String phone) {
    }
}
