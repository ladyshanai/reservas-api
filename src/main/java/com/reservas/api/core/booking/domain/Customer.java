package com.reservas.api.core.booking.domain;

import java.util.Objects;

import com.reservas.api.common.domain.PhoneNumber;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Who made the booking, so the company can contact them. Customers have no account. */
@Embeddable
public class Customer {

    @Column(name = "customer_name", nullable = false, length = 120)
    private String name;

    @Column(name = "customer_phone", nullable = false, length = 15)
    private String phone;

    @Column(name = "customer_email", length = 254)
    private String email;

    protected Customer() {
        // required by JPA
    }

    public Customer(String name, String phone, String email) {
        this.name = Objects.requireNonNull(name, "name").trim();
        this.phone = PhoneNumber.normalize(phone);
        this.email = email == null || email.isBlank() ? null : email.trim();
    }

    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
}
