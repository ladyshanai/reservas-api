package com.reservas.api.core.bookingaccess.domain;

import java.time.Instant;
import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Single-use code that gives another browser access to a booking. Using it, or issuing a new one, deletes it. */
@Entity
@Table(name = "booking_access_code")
public class BookingAccessCode extends TenantEntity {

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @Column(name = "code_hash", nullable = false, updatable = false, length = 100)
    private String codeHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    protected BookingAccessCode() {
        // required by JPA
    }

    public BookingAccessCode(Long bookingId, String codeHash, Instant expiresAt) {
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.codeHash = Objects.requireNonNull(codeHash, "codeHash");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public Long getBookingId() { return bookingId; }
    public String getCodeHash() { return codeHash; }
}
