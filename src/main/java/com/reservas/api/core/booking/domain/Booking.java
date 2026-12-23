package com.reservas.api.core.booking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Common part of every booking. Module-specific data lives in the module tables.
 * Status only changes through valid transitions.
 */
@Entity
@Table(name = "booking")
public class Booking extends TenantEntity {

    private static final Set<BookingStatus> FINAL_STATUSES = EnumSet.of(BookingStatus.REJECTED,
            BookingStatus.CANCELLED, BookingStatus.EXPIRED, BookingStatus.COMPLETED);

    @Column(nullable = false, updatable = false, length = BookingCode.LENGTH)
    private String code;

    @Embedded
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false, updatable = false)
    private Offering offering;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private Slot slot;

    @Column(name = "booking_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int seats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "applied_price", precision = 12, scale = 2)
    private BigDecimal appliedPrice;

    /** Until when an unpaid booking holds its seats (or day). Null for bookings that are not paid online. */
    @Column(name = "payment_due_at")
    private Instant paymentDueAt;

    /** Identifies the request that made it, so a retry does not book twice. Null if the client sent none. */
    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Booking() {
        // required by JPA
    }

    private Booking(String code, Customer customer) {
        this.code = BookingCode.normalize(code).orElseThrow(() -> new IllegalArgumentException("Invalid code"));
        this.customer = Objects.requireNonNull(customer, "customer");
    }

    /**
     * Only the customer who made it, by its code and phone, can manage it without an account.
     * The phone counts however it is written ("+54 9 2475 40-8616" is "2475408616").
     */
    public boolean belongsTo(String phone, PhoneFormat phones) {
        return phones.same(customer.getPhone(), phone);
    }

    /**
     * Fixed-price booking of seats on a slot (door to door). It holds the seats until it is paid,
     * at most until {@code paymentDueAt}.
     */
    public static Booking awaitingPayment(String code, Customer customer, Offering offering, Slot slot, int seats,
                                          BigDecimal price, Instant paymentDueAt) {
        Objects.requireNonNull(slot, "slot");
        if (seats <= 0) {
            throw new BusinessRuleException("La cantidad de lugares debe ser mayor a cero.");
        }
        Booking booking = awaitingPayment(code, customer, offering, slot.getDate(), price, paymentDueAt);
        booking.slot = slot;
        booking.seats = seats;
        return booking;
    }

    /** Fixed-price booking of a whole date, without a slot (exclusive trip), waiting for its payment. */
    public static Booking awaitingPaymentOn(String code, Customer customer, Offering offering, LocalDate date,
                                            BigDecimal price, Instant paymentDueAt) {
        return awaitingPayment(code, customer, offering, date, price, paymentDueAt);
    }

    private static Booking awaitingPayment(String code, Customer customer, Offering offering, LocalDate date,
                                           BigDecimal price, Instant paymentDueAt) {
        if (price == null || price.signum() < 0) {
            throw new BusinessRuleException("El precio no puede ser negativo.");
        }
        Booking booking = new Booking(code, customer);
        booking.offering = Objects.requireNonNull(offering, "offering");
        booking.date = Objects.requireNonNull(date, "date");
        booking.seats = 0;
        booking.status = BookingStatus.PENDING_PAYMENT;
        booking.appliedPrice = price;
        booking.paymentDueAt = Objects.requireNonNull(paymentDueAt, "paymentDueAt");
        return booking;
    }

    /** Quoted booking (e.g. a parcel): waits for the company's price, takes no seats. */
    public static Booking requested(String code, Customer customer, Offering offering, Slot slot) {
        Booking booking = new Booking(code, customer);
        booking.offering = Objects.requireNonNull(offering, "offering");
        booking.slot = Objects.requireNonNull(slot, "slot");
        booking.date = slot.getDate();
        booking.seats = 0;
        booking.status = BookingStatus.REQUESTED;
        return booking;
    }

    /** Remembers the request that makes this booking, before saving it. */
    public Booking requestedAs(UUID requestId) {
        this.requestId = requestId;
        return this;
    }

    /** The company sets (or corrects) the price while the customer has not answered yet. */
    public void quote(BigDecimal price) {
        if (price == null || price.signum() <= 0) {
            throw new BusinessRuleException("El precio cotizado debe ser mayor a cero.");
        }
        moveTo(BookingStatus.QUOTED, "Solo se puede cotizar una solicitud pendiente.",
                BookingStatus.REQUESTED, BookingStatus.QUOTED);
        this.appliedPrice = price;
    }

    public void acceptQuote() {
        moveTo(BookingStatus.CONFIRMED, "Solo se puede aceptar una cotización pendiente.", BookingStatus.QUOTED);
    }

    public void reject() {
        moveTo(BookingStatus.REJECTED, "La solicitud ya no se puede rechazar.",
                BookingStatus.REQUESTED, BookingStatus.QUOTED);
    }

    /** The payment was approved: the booking is confirmed. */
    public void confirmPayment() {
        moveTo(BookingStatus.CONFIRMED, "La reserva no está esperando un pago.", BookingStatus.PENDING_PAYMENT);
    }

    /** True while it waits for its payment and the time to pay has run out. */
    public boolean isPaymentOverdue(Instant now) {
        return status == BookingStatus.PENDING_PAYMENT && !now.isBefore(paymentDueAt);
    }

    /** Not paid in time. Whoever holds its seats or day must give them back. */
    public void expire() {
        moveTo(BookingStatus.EXPIRED, "La reserva no está esperando un pago.", BookingStatus.PENDING_PAYMENT);
    }

    public void markPickedUp() {
        moveTo(BookingStatus.PICKED_UP, "Solo se puede retirar un pedido confirmado.", BookingStatus.CONFIRMED);
    }

    public void markDelivered() {
        moveTo(BookingStatus.COMPLETED, "Solo se puede entregar un pedido retirado.", BookingStatus.PICKED_UP);
    }

    /** Trip done (exclusive trip). Parcels end with {@link #markDelivered()}. */
    public void complete() {
        moveTo(BookingStatus.COMPLETED, "Solo se puede completar una reserva confirmada.", BookingStatus.CONFIRMED);
    }

    public void cancel() {
        if (FINAL_STATUSES.contains(status) || status == BookingStatus.PICKED_UP) {
            throw new BusinessRuleException("La reserva ya no se puede cancelar.");
        }
        this.status = BookingStatus.CANCELLED;
    }

    private void moveTo(BookingStatus target, String errorMessage, BookingStatus... allowedFrom) {
        if (!Set.of(allowedFrom).contains(status)) {
            throw new BusinessRuleException(errorMessage);
        }
        this.status = target;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String getCode() { return code; }
    public Customer getCustomer() { return customer; }
    public Offering getOffering() { return offering; }
    public Slot getSlot() { return slot; }
    public LocalDate getDate() { return date; }
    public int getSeats() { return seats; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getAppliedPrice() { return appliedPrice; }
    public Instant getPaymentDueAt() { return paymentDueAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
