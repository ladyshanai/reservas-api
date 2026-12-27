package com.reservas.api.core.offering.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.route.domain.Route;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Weekly rule of an offering, stored as data.
 * Empty departure time = enabled day with time to be agreed. Empty capacity = no seat limit,
 * or a departure without seats (parcels on their own).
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_id")
    private Route route;

    private Integer capacity;

    @Column(nullable = false)
    private boolean active = true;

    protected OfferingSchedule() {
        // required by JPA
    }

    public OfferingSchedule(Offering offering, DayOfWeek dayOfWeek, LocalTime departureTime, @Nullable Route route,
                            Integer capacity) {
        this.offering = Objects.requireNonNull(offering, "offering");
        this.dayOfWeek = Objects.requireNonNull(dayOfWeek, "dayOfWeek");
        apply(departureTime, route, capacity);
    }

    /** Changes time, route and capacity. Which of them it needs depends on its service (see ScheduleRules). */
    public void update(LocalTime newTime, @Nullable Route newRoute, Integer newCapacity) {
        apply(newTime, newRoute, newCapacity);
    }

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    private void apply(LocalTime newTime, @Nullable Route newRoute, Integer newCapacity) {
        if (newCapacity != null && newCapacity <= 0) {
            throw new BusinessRuleException("El cupo debe ser mayor a cero.");
        }
        this.departureTime = newTime;
        this.route = newRoute;
        this.capacity = newCapacity;
    }

    public Offering getOffering() { return offering; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getDepartureTime() { return departureTime; }
    public @Nullable Route getRoute() { return route; }
    public @Nullable Long getRouteId() { return route == null ? null : route.getId(); }
    public Integer getCapacity() { return capacity; }
    public boolean isActive() { return active; }
}
