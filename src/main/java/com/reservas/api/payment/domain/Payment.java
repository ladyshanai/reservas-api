package com.reservas.api.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.booking.domain.Booking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Online payment of a booking. One per booking: starting the checkout again reuses it. */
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
    public void startCheckout(String provider, String externalId) {
        if (status != PaymentStatus.PENDING) {
            throw new BusinessRuleException("La reserva ya no espera un pago.");
        }
        this.provider = Objects.requireNonNull(provider, "provider");
        this.externalId = Objects.requireNonNull(externalId, "externalId");
    }

    public void approve() {
        requirePending();
        this.status = PaymentStatus.APPROVED;
    }

    public void expire() {
        requirePending();
        this.status = PaymentStatus.EXPIRED;
    }

    private void requirePending() {
        if (status != PaymentStatus.PENDING) {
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
    public PaymentStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
}
