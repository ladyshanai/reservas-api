package com.reservas.api.core.bookingaccess.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.security.Sha256;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.bookingaccess.domain.BookingAccess;
import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent.Type;
import com.reservas.api.core.bookingaccess.domain.BrowserKey;
import com.reservas.api.core.bookingaccess.repository.BookingAccessRepository;

/**
 * Which browsers may manage which bookings. The private key of the browser is the only proof: neither the booking
 * code nor anything the customer told us (their phone) is enough. Always within the current company.
 */
@Service
public class BookingAccesses {

    static final String NOT_FOUND = "No encontramos esa reserva en este dispositivo.";

    /** How long a repeated booking request may still get the access that was lost with its answer. */
    static final Duration RETRY_WINDOW = Duration.ofMinutes(10);

    private final BookingRepository bookings;
    private final BookingAccessRepository accesses;
    private final AccessPolicy policy;
    private final BookingAccessAudit audit;
    private final Clock clock;

    public BookingAccesses(BookingRepository bookings, BookingAccessRepository accesses, AccessPolicy policy,
                           BookingAccessAudit audit, Clock clock) {
        this.bookings = bookings;
        this.accesses = accesses;
        this.policy = policy;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * The booking, if this browser may manage it. A booking that does not exist, one of someone else and one whose
     * access ended get the same answer.
     */
    @Transactional(readOnly = true)
    public Booking require(String code, @Nullable String browserKey) {
        return find(code, browserKey).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    /** Every booking this browser may manage, the latest trips first. */
    @Transactional(readOnly = true)
    public List<Booking> bookingsOf(@Nullable String browserKey) {
        return browserKey == null ? List.of()
                : accesses.findBookingsOf(Sha256.of(browserKey), policy.firstOpenTripDay());
    }

    /**
     * Lets a browser manage a booking and returns the key its cookie must carry. A key this company never gave out
     * is not accepted: the browser gets a new one. Call it inside the transaction that makes the booking or uses
     * the access code up.
     *
     * @param retrySecret secret sent with a new booking, to recognize the same request if it comes again
     */
    @Transactional
    public String grant(Long bookingId, @Nullable String browserKey, @Nullable String retrySecret) {
        String key = browserKey != null && accesses.existsByKeyHash(Sha256.of(browserKey))
                ? browserKey : BrowserKey.random();
        String keyHash = Sha256.of(key);
        if (!accesses.existsByBookingIdAndKeyHash(bookingId, keyHash)) {
            accesses.save(new BookingAccess(bookingId, keyHash,
                    retrySecret == null ? null : Sha256.of(retrySecret), clock.instant()));
            audit.record(bookingId, Type.ACCESS_GRANTED);
        }
        return key;
    }

    /**
     * The answer to a booking request got lost and it came again. Its identifier is not a secret, so it never gives
     * access by itself: the browser must already have it, or prove for a few minutes that it sent the first one.
     *
     * @return empty if that request made no booking
     */
    @Transactional
    public Optional<RepeatedRequest> repeated(UUID requestId, @Nullable String browserKey,
                                              @Nullable String retrySecret) {
        return bookings.findByRequestId(requestId).map(booking -> {
            if (find(booking.getCode(), browserKey).isPresent()) {
                return new RepeatedRequest(booking.getCode(), browserKey);
            }
            if (retrySecret == null || !accesses.existsByBookingIdAndRetryHashAndCreatedAtAfter(booking.getId(),
                    Sha256.of(retrySecret), clock.instant().minus(RETRY_WINDOW))) {
                throw new ConflictException(
                        "Ese pedido ya se hizo. Buscá la reserva en Mis reservas con el código que te mandamos.");
            }
            return new RepeatedRequest(booking.getCode(), grant(booking.getId(), browserKey, null));
        });
    }

    /** "Olvidar en este dispositivo": only this booking and only this browser. Nothing to forget is not an error. */
    @Transactional
    public void forget(String code, @Nullable String browserKey) {
        find(code, browserKey).ifPresent(booking -> {
            accesses.deleteByBookingIdAndKeyHash(booking.getId(), Sha256.of(browserKey));
            audit.record(booking.getId(), Type.ACCESS_REVOKED);
        });
    }

    /** The customer lost their device: no browser may manage the booking until it uses a new access code. */
    @Transactional
    public void revokeAll(Long bookingId, Long adminId) {
        if (accesses.deleteByBookingId(bookingId) > 0) {
            audit.record(bookingId, Type.ACCESS_REVOKED, adminId);
        }
    }

    private Optional<Booking> find(String code, @Nullable String browserKey) {
        if (browserKey == null) {
            return Optional.empty();
        }
        return BookingCode.normalize(code).flatMap(bookings::findByCode)
                .filter(policy::isOpen)
                .filter(booking -> accesses.existsByBookingIdAndKeyHash(booking.getId(), Sha256.of(browserKey)));
    }

    /** The booking a repeated request had already made, and the key of the browser that may manage it. */
    public record RepeatedRequest(String bookingCode, String browserKey) {
    }
}
