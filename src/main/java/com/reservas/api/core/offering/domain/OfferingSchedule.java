package com.reservas.api.core.offering.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Weekly rule of an offering, stored as data.
 * Empty departure time = enabled day with time to be agreed. Empty capacity = no seat limit.
 */
@Entity
@Table(name = "offering_schedule")
public class OfferingSchedule extends TenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false)
    private Offering offering;

    @Convert(converter = DayOfWeekConverter.class)
    @Column(name = "day_of_week", nullable = false, columnDefinition = "smallint")
    private DayOfWeek dayOfWeek;

    @Column(name = "departure_time")
    private LocalTime departureTime;

    @Column(length = 80)
    private String route;

    private Integer capacity;

    @Column(nullable = false)
    private boolean active = true;

    protected OfferingSchedule() {
        // required by JPA
    }

    public OfferingSchedule(Offering offering, DayOfWeek dayOfWeek, LocalTime departureTime, String route,
                            Integer capacity) {
        this.offering = Objects.requireNonNull(offering, "offering");
        this.dayOfWeek = Objects.requireNonNull(dayOfWeek, "dayOfWeek");
        apply(departureTime, route, capacity);
    }

    /** True for rules with a fixed time, which produce slots (door to door). */
    public boolean producesSlots() {
        return departureTime != null;
    }

    /**
     * Changes time, route and capacity. A rule keeps its kind:
     * a rule with a fixed time keeps one, an on-request rule (time agreed per trip) stays without time.
     */
    public void update(LocalTime newTime, String newRoute, Integer newCapacity) {
        if (producesSlots() != (newTime != null)) {
            throw new BusinessRuleException(producesSlots()
                    ? "Este horario tiene hora fija: indicá la hora."
                    : "Este servicio se coordina por viaje: no lleva hora fija.");
        }
        apply(newTime, newRoute, newCapacity);
    }

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    private void apply(LocalTime newTime, String newRoute, Integer newCapacity) {
        if (newCapacity != null && newCapacity <= 0) {
            throw new BusinessRuleException("El cupo debe ser mayor a cero.");
        }
        if (newTime != null && newCapacity == null) {
            throw new BusinessRuleException("Un horario con hora fija necesita un cupo.");
        }
        this.departureTime = newTime;
        this.route = newRoute == null || newRoute.isBlank() ? null : newRoute.trim();
        this.capacity = newCapacity;
    }

    public Offering getOffering() { return offering; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getDepartureTime() { return departureTime; }
    public String getRoute() { return route; }
    public Integer getCapacity() { return capacity; }
    public boolean isActive() { return active; }
}
