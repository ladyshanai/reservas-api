package com.reservas.api.transfers.service;

import java.util.Objects;

import com.reservas.api.core.booking.domain.Customer;

/** Who books and from where (the IP only counts towards the daily limit, it is never stored). */
public record NewBooking(Customer customer, String clientIp) {

    public NewBooking {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(clientIp, "clientIp");
    }
}
