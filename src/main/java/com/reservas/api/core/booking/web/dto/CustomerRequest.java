package com.reservas.api.core.booking.web.dto;

import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.phone.ValidPhone;
import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Contact data the customer leaves with every booking (there are no customer accounts).
 * {@code notifyBy} is where the booking code is sent; WhatsApp when it is missing.
 * The phone is stored in the single form the {@link PhoneFormat} gives it, however it was typed.
 */
public record CustomerRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 120, message = "El nombre admite hasta 120 caracteres") String name,
        @NotBlank(message = "El teléfono es obligatorio")
        @Size(max = 30, message = "El teléfono admite hasta 30 caracteres") @ValidPhone String phone,
        @Email(message = "El email no es válido")
        @Size(max = 254, message = "El email es demasiado largo") String email,
        ContactChannel notifyBy) {

    public Customer toCustomer(PhoneFormat phones) {
        return new Customer(name, phones.require(phone), email);
    }

    public ContactChannel channel() {
        return ContactChannel.orDefault(notifyBy);
    }
}
