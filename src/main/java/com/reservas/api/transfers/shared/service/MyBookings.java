package com.reservas.api.transfers.shared.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.bookingaccess.service.BookingAccesses;
import com.reservas.api.payment.service.PaymentSummaries;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.shared.web.dto.MyBookingResponse;

/** "Mis reservas": every booking a browser may manage, of any service. Three queries, whatever the bookings. */
@Service
public class MyBookings {

    private final BookingAccesses accesses;
    private final ExclusiveTripRepository trips;
    private final PaymentSummaries payments;
    private final Clock clock;

    public MyBookings(BookingAccesses accesses, ExclusiveTripRepository trips, PaymentSummaries payments,
                      Clock clock) {
        this.accesses = accesses;
        this.trips = trips;
        this.payments = payments;
        this.clock = clock;
    }

    /** The latest trips first. Empty for a browser without any. */
    @Transactional(readOnly = true)
    public List<MyBookingResponse> of(@Nullable String browserKey) {
        List<Booking> bookings = accesses.bookingsOf(browserKey);
        if (bookings.isEmpty()) {
            return List.of();
        }
        List<Long> ids = bookings.stream().map(Booking::getId).toList();
        Map<Long, ExclusiveTrip> tripOf = trips.findByBookingIdIn(ids).stream()
                .collect(Collectors.toMap(trip -> trip.getBooking().getId(), Function.identity()));
        Map<Long, PaymentSummary> paymentOf = payments.of(ids);
        LocalDate today = LocalDate.now(clock);
        return bookings.stream().map(booking -> {
            PaymentSummary payment = paymentOf.get(booking.getId());
            return MyBookingResponse.from(booking, tripOf.get(booking.getId()),
                    payment == null ? null : payment.status(), today);
        }).toList();
    }
}
