package com.reservas.api.transfers.service;

import java.util.Objects;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;

/**
 * Who books, from where (the IP only counts towards the daily limit, it is never stored)
 * and where they want to receive their booking code.
 */
public record NewBooking(Customer customer, String clientIp, ContactChannel notifyBy) {

    public NewBooking {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(clientIp, "clientIp");
        Objects.requireNonNull(notifyBy, "notifyBy");
    }
}
