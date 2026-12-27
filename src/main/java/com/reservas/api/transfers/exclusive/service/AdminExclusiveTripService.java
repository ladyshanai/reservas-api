package com.reservas.api.transfers.exclusive.service;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.service.BookingCancelled;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;

/** Company side of exclusive trips: review them, complete or cancel them (the price is fixed). */
@Service
public class AdminExclusiveTripService {

    private final ExclusiveTripRepository trips;
    private final ApplicationEventPublisher events;

    public AdminExclusiveTripService(ExclusiveTripRepository trips, ApplicationEventPublisher events) {
        this.trips = trips;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<ExclusiveTrip> list(BookingStatus status) {
        return status == null
                ? trips.findAllByOrderByBookingDateAscIdAsc()
                : trips.findByBookingStatusOrderByBookingDateAscIdAsc(status);
    }

    @Transactional(readOnly = true)
    public ExclusiveTrip get(Long tripId) {
        return find(tripId);
    }

    /**
     * Done (COMPLETED), cancelled by the company (CANCELLED, frees the day) or rejected (REJECTED, only
     * requests made before fixed prices).
     */
    @Transactional
    public ExclusiveTrip changeStatus(Long tripId, BookingStatus newStatus) {
        ExclusiveTrip trip = find(tripId);
        switch (newStatus) {
            case COMPLETED -> trip.complete();
            case REJECTED -> trip.reject();
            case CANCELLED -> {
                trip.cancel();
                events.publishEvent(BookingCancelled.of(trip.getBooking()));
            }
            default -> throw new BusinessRuleException("Solo se puede marcar completado, rechazado o cancelado.");
        }
        return trip;
    }

    private ExclusiveTrip find(Long tripId) {
        return trips.findWithCustomerById(tripId)
                .orElseThrow(() -> new NotFoundException("El viaje no existe."));
    }
}
