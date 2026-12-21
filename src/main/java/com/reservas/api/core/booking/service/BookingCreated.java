package com.reservas.api.core.booking.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.ContactChannel;

/**
 * Published when a customer creates a booking. It carries a copy of the data the listeners need,
 * so they never touch the entity once its transaction is over.
 *
 * @param paymentDueAt until when the booking waits for its payment; null when it is not paid online
 */
public record BookingCreated(Long companyId, String code, String offeringName, LocalDate date, String phone,
                             ContactChannel channel, Instant paymentDueAt) {

    public BookingCreated {
        Objects.requireNonNull(companyId, "companyId");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(offeringName, "offeringName");
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(phone, "phone");
        Objects.requireNonNull(channel, "channel");
    }

    /** Call it inside the transaction that saved the booking. */
    public static BookingCreated of(Booking booking, ContactChannel channel) {
        return new BookingCreated(booking.getCompanyId(), booking.getCode(), booking.getOffering().getName(),
                booking.getDate(), booking.getCustomer().getPhone(), channel, booking.getPaymentDueAt());
    }
}
