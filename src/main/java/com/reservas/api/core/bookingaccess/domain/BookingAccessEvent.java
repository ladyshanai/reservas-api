package com.reservas.api.core.bookingaccess.domain;

import java.time.Instant;
import java.util.Objects;

import org.springframework.lang.Nullable;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Audit of the accesses and access codes of a booking. It never holds a credential, not even its hash. */
@Entity
@Table(name = "booking_access_event")
public class BookingAccessEvent extends TenantEntity {

    public enum Type {
        ACCESS_GRANTED, ACCESS_REVOKED, ACCESS_EXPIRED, CODE_ISSUED, CODE_USED, CODE_REVOKED, CODE_EXPIRED
    }

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Type type;

    /** Who did it from the panel; null if it was the customer or the passing of time. */
    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BookingAccessEvent() {
        // required by JPA
    }

    public BookingAccessEvent(Long bookingId, Type type, @Nullable Long userId, Instant createdAt) {
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.type = Objects.requireNonNull(type, "type");
        this.userId = userId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }
}
