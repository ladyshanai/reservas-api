package com.reservas.api.core.slot.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingSchedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** A concrete departure or time slot with its capacity. */
@Entity
@Table(name = "slot")
public class Slot extends TenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false)
    private Offering offering;

    /** Weekly rule this slot was generated from (null for slots created by hand). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private OfferingSchedule schedule;

    @Column(name = "slot_date", nullable = false)
    private LocalDate date;

    @Column(name = "departure_time", nullable = false)
    private LocalTime departureTime;

    @Column(length = 80)
    private String route;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "booked_seats", nullable = false)
    private int bookedSeats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SlotStatus status = SlotStatus.ACTIVE;

    @Version
    @Column(nullable = false)
    private long version;

    protected Slot() {
        // required by JPA
    }

    public Slot(Offering offering, LocalDate date, LocalTime departureTime, String route, int capacity) {
        if (capacity < 0) {
            throw new BusinessRuleException("La capacidad no puede ser negativa.");
        }
        this.offering = Objects.requireNonNull(offering, "offering");
        this.date = Objects.requireNonNull(date, "date");
        this.departureTime = Objects.requireNonNull(departureTime, "departureTime");
        this.route = route;
        this.capacity = capacity;
    }

    /** Slot generated from a weekly rule. */
    public static Slot fromSchedule(OfferingSchedule rule, LocalDate date) {
        Slot slot = new Slot(rule.getOffering(), date, rule.getDepartureTime(), rule.getRoute(), rule.getCapacity());
        slot.schedule = rule;
        return slot;
    }

    /** New seat limit. Never below the seats already sold (the database checks it too). */
    public void changeCapacity(int newCapacity) {
        if (newCapacity < bookedSeats) {
            throw new BusinessRuleException("La salida ya tiene más lugares vendidos que el cupo nuevo.");
        }
        this.capacity = newCapacity;
    }

    public void reschedule(LocalTime newTime, String newRoute) {
        this.departureTime = Objects.requireNonNull(newTime, "newTime");
        this.route = newRoute;
    }

    /** Cancelled by the company: nothing else can be booked on it. */
    public void cancel() {
        this.status = SlotStatus.CANCELLED;
        this.bookedSeats = 0;
    }

    /** Back in service after its blocked days were freed. Its old bookings stay cancelled. */
    public void reopen() {
        this.status = SlotStatus.ACTIVE;
    }

    /** False once its weekly rule was deactivated: it only runs for the customers it already has. */
    public boolean takesNewBookings() {
        return status == SlotStatus.ACTIVE && isFromActiveRule();
    }

    /** True too for slots created by hand, which have no rule. */
    public boolean isFromActiveRule() {
        return schedule == null || schedule.isActive();
    }

    public int freeSeats() {
        return capacity - bookedSeats;
    }

    public LocalDateTime departsAt() {
        return LocalDateTime.of(date, departureTime);
    }

    public boolean hasDeparted(LocalDateTime now) {
        return !departsAt().isAfter(now);
    }

    /** Takes seats for a booking. Validates that the slot can still be booked. */
    public void bookSeats(int seats, LocalDateTime now) {
        requirePositive(seats);
        requireTakesNewBookings(now);
        if (seats > freeSeats()) {
            throw new BusinessRuleException("No hay lugares suficientes en esta salida.");
        }
        bookedSeats += seats;
    }

    /** Fails if nothing new can be booked on it: closed, or its weekly rule was deactivated. */
    public void requireTakesNewBookings(LocalDateTime now) {
        requireOpen(now);
        if (!takesNewBookings()) {
            throw new BusinessRuleException("La salida ya no recibe reservas.");
        }
    }

    /** Fails if the slot is cancelled or already left: not even its own bookings can go on. */
    public void requireOpen(LocalDateTime now) {
        if (status != SlotStatus.ACTIVE) {
            throw new BusinessRuleException("La salida está cancelada.");
        }
        if (hasDeparted(now)) {
            throw new BusinessRuleException("La salida ya partió.");
        }
    }

    /** Gives back the seats of a cancelled booking. */
    public void releaseSeats(int seats) {
        requirePositive(seats);
        bookedSeats = Math.max(0, bookedSeats - seats);
    }

    private static void requirePositive(int seats) {
        if (seats <= 0) {
            throw new BusinessRuleException("La cantidad de lugares debe ser mayor a cero.");
        }
    }

    public Offering getOffering() { return offering; }
    public OfferingSchedule getSchedule() { return schedule; }
    public LocalDate getDate() { return date; }
    public LocalTime getDepartureTime() { return departureTime; }
    public String getRoute() { return route; }
    public int getCapacity() { return capacity; }
    public int getBookedSeats() { return bookedSeats; }
    public SlotStatus getStatus() { return status; }
}
