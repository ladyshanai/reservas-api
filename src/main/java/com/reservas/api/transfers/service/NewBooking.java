package com.reservas.api.transfers.service;

import java.util.Objects;
import java.util.UUID;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;

/**
 * Who books, from where (the IP only counts towards the daily limit, it is never stored)
 * and where they want to receive their booking code.
 *
 * @param requestId identifies the request, so a retry does not book twice; null if the client sent none
 */
public record NewBooking(Customer customer, String clientIp, ContactChannel notifyBy, UUID requestId) {

    public NewBooking {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(clientIp, "clientIp");
        Objects.requireNonNull(notifyBy, "notifyBy");
    }
}
