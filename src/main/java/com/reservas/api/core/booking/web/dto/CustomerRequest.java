package com.reservas.api.core.booking.web.dto;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Contact data the customer leaves with every booking (there are no customer accounts).
 * {@code notifyBy} is where the booking code is sent; WhatsApp when it is missing.
 */
public record CustomerRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 120, message = "El nombre admite hasta 120 caracteres") String name,
        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "^[0-9 +()\\-]{8,30}$", message = "El teléfono no es válido") String phone,
        @Email(message = "El email no es válido")
        @Size(max = 254, message = "El email es demasiado largo") String email,
        ContactChannel notifyBy) {

    public Customer toCustomer() {
        return new Customer(name, phone, email);
    }

    public ContactChannel channel() {
        return ContactChannel.orDefault(notifyBy);
    }
}
