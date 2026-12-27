package com.reservas.api.core.user.domain;

import java.time.Instant;
import java.util.Objects;

import org.springframework.lang.Nullable;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Single-use link with which someone of the staff chooses their password. One per account: a new one replaces it. */
@Entity
@Table(name = "account_link")
public class AccountLink extends TenantEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    /** The key itself is never stored: whoever reads the database cannot use it. */
    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AccountLink() {
        // required by JPA
    }

    public AccountLink(Long userId) {
        this.userId = Objects.requireNonNull(userId, "userId");
    }

    /**
     * Whatever link the account had stops working.
     *
     * @param createdBy null if it was whoever runs the platform
     */
    public void renew(String newKeyHash, Instant now, Instant newExpiry, @Nullable Long createdBy) {
        this.keyHash = Objects.requireNonNull(newKeyHash, "newKeyHash");
        this.createdAt = Objects.requireNonNull(now, "now");
        this.expiresAt = Objects.requireNonNull(newExpiry, "newExpiry");
        this.createdBy = createdBy;
        this.usedAt = null;
    }

    public boolean isUsable(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }

    public void use(Instant now) {
        this.usedAt = Objects.requireNonNull(now, "now");
    }

    public Long getUserId() { return userId; }
}
