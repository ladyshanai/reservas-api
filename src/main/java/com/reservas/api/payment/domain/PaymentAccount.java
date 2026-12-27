package com.reservas.api.payment.domain;

import java.time.Instant;
import java.util.Objects;

import org.springframework.lang.Nullable;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * The account at the payment provider where a company collects. One per company. Its tokens are always encrypted here:
 * only {@code PaymentAccounts} reads them.
 */
@Entity
@Table(name = "payment_account")
public class PaymentAccount extends TenantEntity {

    @Column(name = "external_id", nullable = false, length = 40)
    private String externalId;

    @Column(length = 160)
    private String holder;

    @Column(nullable = false)
    private boolean live;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentAccountStatus status;

    @Column(name = "access_token", columnDefinition = "text")
    private String accessToken;

    @Column(name = "refresh_token", columnDefinition = "text")
    private String refreshToken;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "renewing_until")
    private Instant renewingUntil;

    @Column(name = "connected_by", nullable = false)
    private Long connectedBy;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    /** Also how a new one starts: it does not exist until the provider gives its permissions. */
    public void connect(String externalId, @Nullable String holder, boolean live, SealedTokens tokens, Long adminId,
                        Instant now) {
        this.externalId = Objects.requireNonNull(externalId, "externalId");
        this.holder = holder;
        this.live = live;
        this.connectedBy = Objects.requireNonNull(adminId, "adminId");
        this.connectedAt = Objects.requireNonNull(now, "now");
        this.status = PaymentAccountStatus.CONNECTED;
        renew(tokens);
    }

    public void renew(SealedTokens tokens) {
        this.accessToken = tokens.access();
        this.refreshToken = tokens.refresh();
        this.expiresAt = tokens.expiresAt();
        this.renewingUntil = null;
    }

    /** Whether nobody else is renewing its tokens now. */
    public boolean canStartRenewal(Instant now) {
        return hasTokens() && (renewingUntil == null || !now.isBefore(renewingUntil));
    }

    public void startRenewal(Instant until) {
        this.renewingUntil = Objects.requireNonNull(until, "until");
    }

    public void stopRenewal() {
        this.renewingUntil = null;
    }

    public void startClosing() {
        requireTokens();
        this.status = PaymentAccountStatus.CLOSING;
    }

    /** It could not be disconnected: it goes on as before. */
    public void stopClosing() {
        if (status == PaymentAccountStatus.CLOSING) {
            this.status = PaymentAccountStatus.CONNECTED;
        }
    }

    public void loseAccess() {
        dropTokens();
        this.status = PaymentAccountStatus.RECONNECT;
    }

    public void disconnect() {
        dropTokens();
        this.status = PaymentAccountStatus.DISCONNECTED;
    }

    private void dropTokens() {
        this.accessToken = null;
        this.refreshToken = null;
        this.renewingUntil = null;
    }

    /** Whether it may be asked about its payments. */
    public boolean hasTokens() {
        return accessToken != null;
    }

    private void requireTokens() {
        if (!hasTokens()) {
            throw new IllegalStateException("Payment account " + getId() + " is " + status);
        }
    }

    public boolean isConnected() {
        return status == PaymentAccountStatus.CONNECTED;
    }

    public boolean isDisconnected() {
        return status == PaymentAccountStatus.DISCONNECTED;
    }

    public String getExternalId() { return externalId; }
    public String getHolder() { return holder; }
    public boolean isLive() { return live; }
    public PaymentAccountStatus getStatus() { return status; }
    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public Instant getExpiresAt() { return expiresAt; }
    public Long getConnectedBy() { return connectedBy; }
    public Instant getConnectedAt() { return connectedAt; }

    /** Both encrypted. */
    public record SealedTokens(String access, String refresh, Instant expiresAt) {
    }
}
