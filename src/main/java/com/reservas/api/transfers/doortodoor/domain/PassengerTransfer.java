package com.reservas.api.transfers.doortodoor.domain;

import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.booking.domain.Booking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Transfer data of a passenger booking: where to pick up and drop off. */
@Entity
@Table(name = "passenger_transfer")
public class PassengerTransfer extends TenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    @Column(name = "origin_address", nullable = false, length = 200)
    private String originAddress;

    @Column(name = "destination_address", nullable = false, length = 200)
    private String destinationAddress;

    @Column(name = "flight_code", length = 8)
    private String flightCode;

    protected PassengerTransfer() {
        // required by JPA
    }

    public PassengerTransfer(Booking booking, String originAddress, String destinationAddress, String flightCode) {
        this.booking = Objects.requireNonNull(booking, "booking");
        this.originAddress = Objects.requireNonNull(originAddress, "originAddress").trim();
        this.destinationAddress = Objects.requireNonNull(destinationAddress, "destinationAddress").trim();
        this.flightCode = flightCode == null || flightCode.isBlank() ? null : flightCode.trim().toUpperCase();
    }

    public Booking getBooking() { return booking; }
    public String getOriginAddress() { return originAddress; }
    public String getDestinationAddress() { return destinationAddress; }
    public String getFlightCode() { return flightCode; }
}
