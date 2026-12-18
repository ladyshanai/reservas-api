package com.reservas.api.core.booking.web.dto;

import com.reservas.api.core.booking.domain.Customer;

/** Who made a booking, so the company can contact them. Only shown to the admin and to that customer. */
public record CustomerResponse(String name, String phone, String email) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getName(), customer.getPhone(), customer.getEmail());
    }
}
