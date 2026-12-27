package com.reservas.api.core.bookingaccess.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.exception.TooManyAttemptsException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.AttemptQuota;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.core.bookingaccess.domain.BookingAccessCode;
import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent.Type;
import com.reservas.api.core.bookingaccess.repository.BookingAccessCodeRepository;

/**
 * Single-use codes that give another browser access to a booking: the customer asks for one on a browser that
 * already has it, or the company dictates one to who lost theirs. They look like booking codes (8 random characters,
 * about 40 bits), last minutes and only the last one issued works.
 */
@Service
public class AccessCodes {

    static final String INVALID = "El código de acceso no es correcto o ya venció. Pedí uno nuevo.";

    private final BookingAccesses accesses;
    private final BookingAccessCodeRepository codes;
    private final BookingRepository bookings;
    private final BookingLookup lookup;
    private final AccessPolicy policy;
    private final BookingAccessAudit audit;
    private final PasswordEncoder encoder;
    private final AttemptQuota attempts;
    private final TransactionOperations transaction;
    private final CurrentTenant tenant;
    private final Clock clock;

    public AccessCodes(BookingAccesses accesses, BookingAccessCodeRepository codes, BookingRepository bookings,
                       BookingLookup lookup, AccessPolicy policy, BookingAccessAudit audit, PasswordEncoder encoder,
                       @Qualifier(AttemptLimitConfig.ACCESS_CODE) AttemptQuota attempts,
                       TransactionOperations transaction, CurrentTenant tenant, Clock clock) {
        this.accesses = accesses;
        this.codes = codes;
        this.bookings = bookings;
        this.lookup = lookup;
        this.policy = policy;
        this.audit = audit;
        this.encoder = encoder;
        this.attempts = attempts;
        this.transaction = transaction;
        this.tenant = tenant;
        this.clock = clock;
    }

    /** "Usar en otro dispositivo". */
    @Transactional
    public IssuedCode issueForAnotherDevice(String bookingCode, @Nullable String browserKey) {
        return issue(accesses.require(bookingCode, browserKey), policy.ownCodeLife(), null);
    }

    /**
     * The company gives access to a customer who has none, once it knows who they are.
     *
     * @param revokePrevious the customer lost their device: the accesses given until now end right away
     */
    @Transactional
    public IssuedCode issueByCompany(Long bookingId, boolean revokePrevious, Long adminId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("La reserva no existe."));
        if (!policy.isOpen(booking)) {
            throw new BusinessRuleException("El viaje fue hace mucho: el cliente ya no puede entrar a esta reserva.");
        }
        if (revokePrevious) {
            accesses.revokeAll(bookingId, adminId);
        }
        return issue(booking, policy.companyCodeLife(), adminId);
    }

    /**
     * Uses a code up and returns the key the cookie of this browser must carry. Not transactional on purpose:
     * each attempt is counted before looking at the code, and has to stay on record.
     */
    public String redeem(String bookingCode, String accessCode, @Nullable String browserKey, String network) {
        Booking booking = lookup.find(bookingCode, network);
        Optional<BookingAccessCode> issued = codes.findByBookingId(booking.getId());
        // The attempts belong to the code issued: a new one starts from zero.
        String key = "%d|%d|%s|%s".formatted(tenant.companyId().orElseThrow(), booking.getId(),
                issued.map(BookingAccessCode::getId).orElse(null), network);
        if (!attempts.take(key)) {
            throw new TooManyAttemptsException();
        }
        Instant now = clock.instant();
        BookingAccessCode right = issued
                .filter(code -> policy.isOpen(booking) && !code.isExpired(now))
                .filter(code -> BookingCode.normalize(accessCode)
                        .filter(typed -> encoder.matches(typed, code.getCodeHash())).isPresent())
                .orElseThrow(() -> new BusinessRuleException(INVALID));
        return transaction.execute(status -> use(right, browserKey));
    }

    private String use(BookingAccessCode code, @Nullable String browserKey) {
        if (codes.consume(code.getId()) == 0) {
            // Another request used it, or a new one replaced it, a moment ago.
            throw new BusinessRuleException(INVALID);
        }
        audit.record(code.getBookingId(), Type.CODE_USED);
        return accesses.grant(code.getBookingId(), browserKey, null);
    }

    private IssuedCode issue(Booking booking, Duration life, @Nullable Long adminId) {
        Instant now = clock.instant();
        codes.findByBookingId(booking.getId()).ifPresent(previous -> {
            codes.consume(previous.getId());
            audit.record(booking.getId(), previous.isExpired(now) ? Type.CODE_EXPIRED : Type.CODE_REVOKED, adminId);
        });
        String code = BookingCode.random();
        Instant expiresAt = now.plus(life);
        codes.save(new BookingAccessCode(booking.getId(), encoder.encode(code), expiresAt));
        audit.record(booking.getId(), Type.CODE_ISSUED, adminId);
        return new IssuedCode(code, expiresAt);
    }

    /** The only moment the code can be read: afterwards only its hash remains. */
    public record IssuedCode(String code, Instant expiresAt) {

        /** Without the code, in case someone logs it. */
        @Override
        public String toString() {
            return "IssuedCode[expiresAt=" + expiresAt + "]";
        }
    }
}
