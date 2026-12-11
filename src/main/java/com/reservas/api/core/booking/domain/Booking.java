package com.reservas.api.core.booking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.user.domain.User;

import jakarta.persistence.Column;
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

    private static final Set<BookingStatus> FINAL_STATUSES =
            EnumSet.of(BookingStatus.REJECTED, BookingStatus.CANCELLED, BookingStatus.COMPLETED);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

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

    /** Fixed-price booking confirmed on the spot (e.g. door to door with a free seat). */
    public static Booking confirmed(User user, Offering offering, Slot slot, int seats, BigDecimal price) {
        Objects.requireNonNull(slot, "slot");
        if (seats <= 0) {
            throw new BusinessRuleException("La cantidad de lugares debe ser mayor a cero.");
        }
        if (price == null || price.signum() < 0) {
            throw new BusinessRuleException("El precio no puede ser negativo.");
        }
        Booking booking = new Booking();
        booking.user = Objects.requireNonNull(user, "user");
        booking.offering = Objects.requireNonNull(offering, "offering");
        booking.slot = slot;
        booking.date = slot.getDate();
        booking.seats = seats;
        booking.status = BookingStatus.CONFIRMED;
        booking.appliedPrice = price;
        return booking;
    }

    /** Quoted booking (e.g. a parcel): waits for the company's price, takes no seats. */
    public static Booking requested(User user, Offering offering, Slot slot) {
        Booking booking = new Booking();
        booking.user = Objects.requireNonNull(user, "user");
        booking.offering = Objects.requireNonNull(offering, "offering");
        booking.slot = Objects.requireNonNull(slot, "slot");
        booking.date = slot.getDate();
        booking.seats = 0;
        booking.status = BookingStatus.REQUESTED;
        return booking;
    }

    /** On-request booking for a date, without a slot (e.g. an exclusive trip). Waits for the company's price. */
    public static Booking requestedOn(User user, Offering offering, LocalDate date) {
        Booking booking = new Booking();
        booking.user = Objects.requireNonNull(user, "user");
        booking.offering = Objects.requireNonNull(offering, "offering");
        booking.date = Objects.requireNonNull(date, "date");
        booking.seats = 0;
        booking.status = BookingStatus.REQUESTED;
        return booking;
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

    public User getUser() { return user; }
    public Offering getOffering() { return offering; }
    public Slot getSlot() { return slot; }
    public LocalDate getDate() { return date; }
    public int getSeats() { return seats; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getAppliedPrice() { return appliedPrice; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
