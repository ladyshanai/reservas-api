package com.reservas.api.transfers.shared.service;

import java.util.Objects;
import java.util.UUID;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;

/**
 * Who books, from where (the network only counts towards the daily limit and is never stored as it is)
 * and where they want to receive their booking code.
 *
 * @param requestId identifies the request, so a retry does not book twice; null if the client sent none
 */
public record NewBooking(Customer customer, String network, ContactChannel notifyBy, UUID requestId) {

    public NewBooking {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(network, "network");
        Objects.requireNonNull(notifyBy, "notifyBy");
    }
}
