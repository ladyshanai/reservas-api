package com.reservas.api.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

import org.springframework.lang.Nullable;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Payment of a booking, online or collected by the company. One per booking: starting the checkout again reuses it. */
@Entity
@Table(name = "payment")
public class Payment extends TenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    @Column(nullable = false, length = 20)
    private String provider;

    @Column(name = "external_id", nullable = false, length = 100)
    private String externalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    /** Page of the open checkout. Null once the company collected the payment itself, or in older payments. */
    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    /** The account of the company at the provider that collects it. Null if it is not online, or it has none. */
    @Column(name = "account_id", length = 40)
    private String accountId;

    /** Nobody could tell how it ended when its booking was closed: it has to be asked again. */
    @Column(name = "outcome_unknown", nullable = false)
    private boolean outcomeUnknown;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    /** The admin who gave the money back from the panel. Null if it was done at the provider. */
    @Column(name = "refunded_by")
    private Long refundedBy;

    /** The provider's notice, the customer and the company may all change it at once: only one wins. */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false)
    private Instant updatedAt;

    protected Payment() {
        // required by JPA
    }

    public Payment(Booking booking, String currency) {
        this.booking = Objects.requireNonNull(booking, "booking");
        this.amount = Objects.requireNonNull(booking.getAppliedPrice(), "amount");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.status = PaymentStatus.PENDING;
    }

    /** A new checkout at the provider (first attempt or a retry). */
    public void startCheckout(String provider, String externalId, String checkoutUrl, @Nullable String accountId) {
        assign(provider, externalId);
        this.accountId = accountId;
        this.checkoutUrl = Objects.requireNonNull(checkoutUrl, "checkoutUrl");
    }

    /**
     * The customer paid the company directly, always the whole amount. It replaces an online checkout that
     * was started and not paid. The reference keeps who recorded it.
     */
    public void collect(ManualPaymentMethod method, Long recordedByUserId) {
        assign(method.name(), "user-" + Objects.requireNonNull(recordedByUserId, "recordedByUserId"));
        this.checkoutUrl = null;
        this.accountId = null;
        approve();
    }

    public void approve() {
        requireOneOf(PaymentStatus.PENDING);
        this.status = PaymentStatus.APPROVED;
    }

    public void expire() {
        requireOneOf(PaymentStatus.PENDING);
        this.status = PaymentStatus.EXPIRED;
    }

    /** The money arrived when the booking could no longer be confirmed. */
    public void oweRefund() {
        requireOneOf(PaymentStatus.PENDING, PaymentStatus.EXPIRED);
        this.status = PaymentStatus.TO_REFUND;
    }

    /**
     * The company may give the money back: it owes it, or the booking it paid for was cancelled.
     * A booking still standing has to be cancelled first, so nobody travels for free by mistake.
     */
    public boolean isRefundable() {
        return status == PaymentStatus.TO_REFUND
                || status == PaymentStatus.APPROVED && booking.getStatus() == BookingStatus.CANCELLED;
    }

    /** Keeps who asked for the refund from the panel. */
    public void refundRequestedBy(Long userId) {
        this.refundedBy = Objects.requireNonNull(userId, "userId");
    }

    /** The whole amount went back to the customer. */
    public void refund(Instant when) {
        requireOneOf(PaymentStatus.APPROVED, PaymentStatus.TO_REFUND, PaymentStatus.DISPUTED);
        this.status = PaymentStatus.REFUNDED;
        this.refundedAt = Objects.requireNonNull(when, "when");
    }

    public void dispute() {
        requireOneOf(PaymentStatus.APPROVED, PaymentStatus.TO_REFUND);
        this.status = PaymentStatus.DISPUTED;
    }

    /** @param unknown false once the provider told how it ended */
    public void markOutcome(boolean unknown) {
        this.outcomeUnknown = unknown;
    }

    /** The money came in, whatever happened to it later. */
    public boolean wasCollected() {
        return status != PaymentStatus.PENDING && status != PaymentStatus.EXPIRED;
    }

    private void assign(String provider, String externalId) {
        if (status != PaymentStatus.PENDING) {
            throw new BusinessRuleException("La reserva ya no espera un pago.");
        }
        this.provider = Objects.requireNonNull(provider, "provider");
        this.externalId = Objects.requireNonNull(externalId, "externalId");
    }

    private void requireOneOf(PaymentStatus... expected) {
        if (!Set.of(expected).contains(status)) {
            throw new IllegalStateException("Payment " + getId() + " is " + status);
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Booking getBooking() { return booking; }
    public String getProvider() { return provider; }
    public String getExternalId() { return externalId; }
    public String getCheckoutUrl() { return checkoutUrl; }
    public String getAccountId() { return accountId; }
    public boolean isOutcomeUnknown() { return outcomeUnknown; }
    public PaymentStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
}
