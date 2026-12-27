package com.reservas.api.transfers.exclusive.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.route.domain.Route;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Exclusive trip data of a booking. It occupies its whole day from the moment it is booked
 * until it is cancelled ({@code confirmedDate}, unique per company in the database).
 */
@Entity
@Table(name = "exclusive_trip")
public class ExclusiveTrip extends TenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    /** Null if the company offers no routes for these trips: only the addresses say where it goes. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_id", updatable = false)
    private Route route;

    /** Name the customer saw: renaming the route does not change it. */
    @Column(name = "route_name", length = 80, updatable = false)
    private String routeName;

    @Column(name = "requested_time", nullable = false)
    private LocalTime requestedTime;

    @Column(name = "agreed_time")
    private LocalTime agreedTime;

    @Column(name = "origin_address", nullable = false, length = 200)
    private String originAddress;

    @Column(name = "destination_address", nullable = false, length = 200)
    private String destinationAddress;

    @Column(nullable = false)
    private int passengers;

    @Column(name = "flight_code", length = 8)
    private String flightCode;

    @Column(name = "confirmed_date")
    private LocalDate confirmedDate;

    protected ExclusiveTrip() {
        // required by JPA
    }

    public ExclusiveTrip(Booking booking, @Nullable Route route, TripDetails details) {
        this.booking = Objects.requireNonNull(booking, "booking");
        this.route = route;
        this.routeName = route == null ? null : route.getName();
        this.requestedTime = Objects.requireNonNull(details.requestedTime(), "requestedTime");
        this.originAddress = details.originAddress().trim();
        this.destinationAddress = details.destinationAddress().trim();
        this.passengers = details.passengers();
        this.flightCode = details.flightCode() == null || details.flightCode().isBlank()
                ? null : details.flightCode().trim().toUpperCase();
        this.confirmedDate = booking.getDate();
    }

    /** Only for requests made before fixed prices (V9), still waiting for the company. */
    public void reject() {
        booking.reject();
    }

    /** Cancelling frees the day for another customer. */
    public void cancel() {
        booking.cancel();
        this.confirmedDate = null;
    }

    /** The booking expired unpaid: the day is free again. */
    public void releaseDay() {
        if (booking.getStatus() != BookingStatus.EXPIRED) {
            throw new IllegalStateException("Only an expired trip gives its day back this way");
        }
        this.confirmedDate = null;
    }

    public void complete() {
        booking.complete();
    }

    /** Agreed date and time (trips quoted before V9), otherwise the requested time. */
    public LocalDateTime departure() {
        return LocalDateTime.of(booking.getDate(), agreedTime != null ? agreedTime : requestedTime);
    }

    public Booking getBooking() { return booking; }
    public @Nullable Route getRoute() { return route; }
    public @Nullable String getRouteName() { return routeName; }
    public LocalTime getRequestedTime() { return requestedTime; }
    public LocalTime getAgreedTime() { return agreedTime; }
    public String getOriginAddress() { return originAddress; }
    public String getDestinationAddress() { return destinationAddress; }
    public int getPassengers() { return passengers; }
    public String getFlightCode() { return flightCode; }
    public LocalDate getConfirmedDate() { return confirmedDate; }

    /** Trip data sent by the customer, already validated by the web layer. */
    public record TripDetails(LocalDate date, LocalTime requestedTime, @Nullable Long routeId,
                              String originAddress, String destinationAddress, int passengers,
                              String flightCode) {
    }
}
