package com.reservas.api.core.route.domain;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.reservas.api.common.persistence.TenantEntity;

/** Where a company travels from and to. Never deleted: old bookings and prices still point to it. */
@Entity
@Table(name = "route")
public class Route extends TenantEntity {

    /** What customers see. */
    @Column(nullable = false, length = 80)
    private String name;

    /** Null only in routes that come from before they had one (V20), until the company completes them. */
    @Column(length = 80)
    private String origin;

    @Column(length = 80)
    private String destination;

    /** Offered in the trips whose time is agreed with each customer. */
    @Column(name = "on_request", nullable = false)
    private boolean onRequest;

    @Column(nullable = false)
    private boolean active = true;

    protected Route() {
        // required by JPA
    }

    public Route(RouteDetails details) {
        change(details);
    }

    public final void change(RouteDetails details) {
        this.name = details.name();
        this.origin = details.origin();
        this.destination = details.destination();
        this.onRequest = details.onRequest();
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public String getName() { return name; }
    public String getOrigin() { return origin; }
    public String getDestination() { return destination; }
    public boolean isOnRequest() { return onRequest; }
    public boolean isActive() { return active; }

    public record RouteDetails(String name, String origin, String destination, boolean onRequest) {

        public RouteDetails {
            name = Objects.requireNonNull(name, "name").trim();
            origin = Objects.requireNonNull(origin, "origin").trim();
            destination = Objects.requireNonNull(destination, "destination").trim();
        }
    }
}
