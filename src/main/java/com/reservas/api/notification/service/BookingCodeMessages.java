package com.reservas.api.notification.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.service.BookingCreated;

/** Text of the message that gives the customer their booking code. */
@Component
public class BookingCodeMessages {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final String lookupUrl;
    private final ZoneId zone;

    public BookingCodeMessages(@Value("${app.notifications.booking-lookup-url}") String lookupUrl,
                               @Value("${app.time-zone}") String timeZone) {
        this.lookupUrl = lookupUrl;
        this.zone = ZoneId.of(timeZone);
    }

    public String bookingCode(BookingCreated booking, String companyName) {
        StringBuilder text = new StringBuilder()
                .append(companyName).append(": tu código de reserva es ").append(readable(booking.code()))
                .append(" (").append(booking.offeringName()).append(", ").append(DATE.format(booking.date()))
                .append(").");
        if (booking.paymentDueAt() != null) {
            text.append(" Pagala antes de las ").append(deadline(booking.paymentDueAt()))
                    .append(" para confirmarla.");
        }
        return text.append(" Consultala en ").append(lookupUrl)
                .append(" con este código y tu teléfono.").toString();
    }

    /** "K7MQ3XPA" -> "K7MQ 3XPA", easier to read and type. */
    private static String readable(String code) {
        int half = code.length() / 2;
        return code.substring(0, half) + " " + code.substring(half);
    }

    /** "15:40 del 21/12/2026": the time to pay may end on another day. */
    private String deadline(Instant instant) {
        ZonedDateTime due = instant.atZone(zone);
        return TIME.format(due) + " del " + DATE.format(due);
    }
}
