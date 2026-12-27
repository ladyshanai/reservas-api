package com.reservas.api.core.bookingaccess.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.bookingaccess.domain.BookingAccess;
import com.reservas.api.core.bookingaccess.domain.BookingAccessCode;
import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent.Type;
import com.reservas.api.core.bookingaccess.repository.BookingAccessCodeRepository;
import com.reservas.api.core.bookingaccess.repository.BookingAccessRepository;

/** Deletes the accesses and codes of the current company that already ended, and writes it down. */
@Service
public class BookingAccessCleanup {

    private final BookingAccessRepository accesses;
    private final BookingAccessCodeRepository codes;
    private final AccessPolicy policy;
    private final BookingAccessAudit audit;
    private final Clock clock;

    public BookingAccessCleanup(BookingAccessRepository accesses, BookingAccessCodeRepository codes,
                                AccessPolicy policy, BookingAccessAudit audit, Clock clock) {
        this.accesses = accesses;
        this.codes = codes;
        this.policy = policy;
        this.audit = audit;
        this.clock = clock;
    }

    /** They stopped working by themselves when their time came: this only keeps what is stored to a minimum. */
    @Transactional
    public int deleteEnded() {
        List<BookingAccess> endedAccesses = accesses.findOfTripsBefore(policy.firstOpenTripDay());
        accesses.deleteAll(endedAccesses);
        endedAccesses.stream().map(BookingAccess::getBookingId).distinct()
                .forEach(bookingId -> audit.record(bookingId, Type.ACCESS_EXPIRED));

        Instant now = clock.instant();
        List<BookingAccessCode> endedCodes = codes.findByExpiresAtLessThanEqual(now);
        codes.deleteAll(endedCodes);
        endedCodes.forEach(code -> audit.record(code.getBookingId(), Type.CODE_EXPIRED));
        return endedAccesses.size() + endedCodes.size();
    }
}
