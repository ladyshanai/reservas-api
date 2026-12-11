package com.reservas.api.transfers.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.transfers.domain.ExclusiveTrip;
import com.reservas.api.transfers.domain.ExclusiveTrip.TripDetails;
import com.reservas.api.transfers.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.service.ExclusiveTripCalendar.AvailableDay;

/** Customer side of exclusive trips: free days, request, answer the quote, cancel. */
@Service
public class ExclusiveTripService {

    /** Code of the exclusive trip offering (module data, see V2). */
    static final String EXCLUSIVE_OFFERING_CODE = "EXCLUSIVE";

    private final ExclusiveTripRepository trips;
    private final BookingRepository bookings;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final ExclusiveTripCalendar calendar;
    private final Clock clock;

    public ExclusiveTripService(ExclusiveTripRepository trips, BookingRepository bookings,
                                OfferingRepository offerings, UserRepository users,
                                ExclusiveTripCalendar calendar, Clock clock) {
        this.trips = trips;
        this.bookings = bookings;
        this.offerings = offerings;
        this.users = users;
        this.calendar = calendar;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AvailableDay> availableDays(LocalDate from, LocalDate to) {
        return calendar.availableDays(offering(), from, to);
    }

    @Transactional
    public ExclusiveTrip request(Long userId, TripDetails details) {
        Offering offering = offering();
        calendar.requireAvailable(offering, details.date(), details.passengers());
        Booking booking = bookings.save(Booking.requestedOn(users.getReferenceById(userId), offering, details.date()));
        return trips.save(new ExclusiveTrip(booking, details));
    }

    @Transactional(readOnly = true)
    public List<ExclusiveTrip> listOwn(Long userId) {
        return trips.findByBookingUserIdOrderByIdDesc(userId);
    }

    @Transactional(readOnly = true)
    public ExclusiveTrip getOwn(Long tripId, Long userId) {
        return findOwn(tripId, userId);
    }

    /** The customer accepts (CONFIRMED) or rejects (REJECTED) the quote, or cancels (CANCELLED). */
    @Transactional
    public ExclusiveTrip changeStatus(Long tripId, Long userId, BookingStatus newStatus) {
        ExclusiveTrip trip = findOwn(tripId, userId);
        switch (newStatus) {
            case CONFIRMED -> confirm(trip);
            case REJECTED -> trip.reject();
            case CANCELLED -> {
                if (!trip.departure().isAfter(LocalDateTime.now(clock))) {
                    throw new BusinessRuleException("El viaje ya empezó: no se puede cancelar.");
                }
                trip.cancel();
            }
            default -> throw new BusinessRuleException("Solo se puede aceptar o rechazar la cotización, o cancelar.");
        }
        return trip;
    }

    private void confirm(ExclusiveTrip trip) {
        if (!trip.departure().isAfter(LocalDateTime.now(clock))) {
            throw new BusinessRuleException("La fecha del viaje ya pasó.");
        }
        calendar.requireNotTaken(trip.getBooking().getDate());
        trip.confirm();
        try {
            trips.saveAndFlush(trip);
        } catch (DataIntegrityViolationException e) {
            // Another customer confirmed the same day at the same time: the database kept only one.
            throw new ConflictException("Ese día ya tiene un viaje exclusivo confirmado.");
        }
    }

    private Offering offering() {
        return offerings.getActiveByCode(EXCLUSIVE_OFFERING_CODE);
    }

    private ExclusiveTrip findOwn(Long tripId, Long userId) {
        return trips.findByIdAndBookingUserId(tripId, userId)
                .orElseThrow(() -> new NotFoundException("El viaje no existe."));
    }
}
