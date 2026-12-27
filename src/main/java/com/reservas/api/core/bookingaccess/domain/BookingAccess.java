package com.reservas.api.core.bookingaccess.domain;

import java.time.Instant;
import java.util.Objects;

import org.springframework.lang.Nullable;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A browser may manage a booking. Revoking it deletes the row; what happened stays in {@link BookingAccessEvent}. */
@Entity
@Table(name = "booking_access")
public class BookingAccess extends TenantEntity {

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @Column(name = "key_hash", nullable = false, updatable = false, length = 64)
    private String keyHash;

    /** Hash of the secret sent with the booking request: it proves that a repeated request is from the same customer. */
    @Column(name = "retry_hash", updatable = false, length = 64)
    private String retryHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BookingAccess() {
        // required by JPA
    }

    public BookingAccess(Long bookingId, String keyHash, @Nullable String retryHash, Instant createdAt) {
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.keyHash = Objects.requireNonNull(keyHash, "keyHash");
        this.retryHash = retryHash;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public Long getBookingId() { return bookingId; }
}
