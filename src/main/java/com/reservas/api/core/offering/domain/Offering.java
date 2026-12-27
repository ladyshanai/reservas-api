package com.reservas.api.core.offering.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A service offered by a company (e.g. door to door, parcel, exclusive trip). */
@Entity
@Table(name = "offering")
public class Offering extends TenantEntity {

    @Column(nullable = false, length = 40, updatable = false)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    /** What the website says about it. Null: a general text. */
    @Column(length = 200)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BusinessModule module;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_mode", nullable = false, length = 20)
    private PricingMode pricingMode;

    /** Offering whose slots this one shares, if any. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "base_offering_id")
    private Offering baseOffering;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OfferingStatus status = OfferingStatus.ENABLED;

    /** How many days ahead it can be booked. */
    @Column(name = "booking_window_days", nullable = false)
    private int bookingWindowDays = 60;

    /** How long before the departure it can no longer be booked; 0 = until it leaves. */
    @Column(name = "min_notice_hours", nullable = false)
    private int minNoticeHours;

    /** Most seats in one booking, for the ones with seats. */
    @Column(name = "max_seats", nullable = false)
    private int maxSeats = 10;

    protected Offering() {
        // required by JPA
    }

    public Offering(String code, String name, BusinessModule module, PricingMode pricingMode) {
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.module = Objects.requireNonNull(module, "module");
        this.pricingMode = Objects.requireNonNull(pricingMode, "pricingMode");
    }

    /** Blank goes back to the general text. */
    public void describe(String description) {
        this.description = description == null || description.isBlank() ? null : description.strip();
    }

    /** Takes bookings: the web shows it. */
    public boolean isEnabled() {
        return status == OfferingStatus.ENABLED;
    }

    /** The panel works with it: it takes bookings, or still has some to finish. */
    public boolean isOperational() {
        return status != OfferingStatus.DISABLED;
    }

    public void enable() {
        this.status = OfferingStatus.ENABLED;
    }

    /** Stops taking bookings. From DISABLED only when something to finish turns up (see OfferingStatusService). */
    public void startClosing() {
        this.status = OfferingStatus.CLOSING;
    }

    /** Always after closing, so its customers are attended first. Who calls it checks that nothing is pending. */
    public void disable() {
        if (status == OfferingStatus.ENABLED) {
            throw new BusinessRuleException("Antes de deshabilitar el servicio hay que ponerlo en cierre.");
        }
        this.status = OfferingStatus.DISABLED;
    }

    /** Travels on the departures of another one, with its booking rules. */
    public void shareDeparturesOf(Offering base) {
        this.baseOffering = Objects.requireNonNull(base, "base");
    }

    public void useOwnDepartures() {
        this.baseOffering = null;
    }

    public void changeBookingRules(OfferingBookingRules rules) {
        this.bookingWindowDays = rules.windowDays();
        this.minNoticeHours = rules.minNoticeHours();
        this.maxSeats = rules.maxSeats();
    }

    public OfferingBookingRules bookingRules() {
        return new OfferingBookingRules(bookingWindowDays, minNoticeHours, maxSeats);
    }

    public LocalDate lastBookableDay(LocalDate today) {
        return today.plusDays(bookingWindowDays);
    }

    /** First departure that still respects the notice. */
    public LocalDateTime firstBookableDeparture(LocalDateTime now) {
        return now.plusHours(minNoticeHours);
    }

    /** Whether a departure is neither too close nor too far to be booked now. */
    public boolean isBookableFor(LocalDateTime departure, LocalDateTime now) {
        return !departure.isBefore(firstBookableDeparture(now))
                && !departure.toLocalDate().isAfter(lastBookableDay(now.toLocalDate()));
    }

    /** Fails with the precise reason if it cannot be booked now for that departure. */
    public void requireBookableFor(LocalDateTime departure, LocalDateTime now) {
        if (departure.toLocalDate().isAfter(lastBookableDay(now.toLocalDate()))) {
            throw new BusinessRuleException("Se puede reservar hasta " + inUnits(bookingWindowDays, "día", "días")
                    + " adelante.");
        }
        if (departure.isBefore(firstBookableDeparture(now))) {
            throw new BusinessRuleException("Hay que reservar con al menos "
                    + inUnits(minNoticeHours, "hora", "horas") + " de anticipación.");
        }
    }

    public void requireSeatsWithinLimit(int seats) {
        if (seats > maxSeats) {
            throw new BusinessRuleException("Se pueden reservar hasta " + inUnits(maxSeats, "lugar", "lugares")
                    + " por vez.");
        }
    }

    private static String inUnits(int amount, String one, String many) {
        return amount + " " + (amount == 1 ? one : many);
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BusinessModule getModule() { return module; }
    public PricingMode getPricingMode() { return pricingMode; }
    public Offering getBaseOffering() { return baseOffering; }
    public OfferingStatus getStatus() { return status; }

    /** How far ahead it is booked, how late and how many seats at once. */
    public record OfferingBookingRules(int windowDays, int minNoticeHours, int maxSeats) {
    }
}
