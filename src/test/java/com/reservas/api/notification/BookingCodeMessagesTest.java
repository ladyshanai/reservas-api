package com.reservas.api.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.notification.service.BookingCodeMessages;

class BookingCodeMessagesTest {

    private final BookingCodeMessages messages =
            new BookingCodeMessages("https://reservas.example/mi-reserva", "America/Argentina/Buenos_Aires");

    @Test
    void givesTheCodeTheServiceAndWhereToLookItUp() {
        String text = messages.bookingCode(booking(null), "CS viajes");

        assertThat(text).isEqualTo("CS viajes: tu código de reserva es K7MQ 3XPA (Paquetería, 23/12/2026)."
                + " Consultala en https://reservas.example/mi-reserva con este código y tu teléfono.");
    }

    @Test
    void remindsTheDeadlineWhenTheBookingWaitsForItsPayment() {
        // 18:40 UTC is 15:40 in Argentina
        String text = messages.bookingCode(booking(Instant.parse("2026-12-21T18:40:00Z")), "CS viajes");

        assertThat(text).contains("Pagala antes de las 15:40 del 21/12/2026 para confirmarla.");
    }

    private static BookingCreated booking(Instant paymentDueAt) {
        return new BookingCreated(1L, "K7MQ3XPA", "Paquetería", LocalDate.of(2026, 12, 23), "2475408616",
                ContactChannel.SMS, paymentDueAt);
    }
}
