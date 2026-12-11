package com.reservas.api.transfers.service;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.ExclusiveTrip;
import com.reservas.api.transfers.repository.ExclusiveTripRepository;

/** Company side of exclusive trips: review requests, quote price and time, close them. */
@Service
public class AdminExclusiveTripService {

    private final ExclusiveTripRepository trips;

    public AdminExclusiveTripService(ExclusiveTripRepository trips) {
        this.trips = trips;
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

    /** Price and agreed time. Without a time, the one requested by the customer is kept. */
    @Transactional
    public ExclusiveTrip quote(Long tripId, BigDecimal price, LocalTime agreedTime) {
        ExclusiveTrip trip = find(tripId);
        trip.quote(price, agreedTime != null ? agreedTime : trip.getRequestedTime());
        return trip;
    }

    /** Done (COMPLETED), rejected (REJECTED) or cancelled by the company (CANCELLED, frees the day). */
    @Transactional
    public ExclusiveTrip changeStatus(Long tripId, BookingStatus newStatus) {
        ExclusiveTrip trip = find(tripId);
        switch (newStatus) {
            case COMPLETED -> trip.complete();
            case REJECTED -> trip.reject();
            case CANCELLED -> trip.cancel();
            default -> throw new BusinessRuleException("Solo se puede marcar completado, rechazado o cancelado.");
        }
        return trip;
    }

    private ExclusiveTrip find(Long tripId) {
        return trips.findWithCustomerById(tripId)
                .orElseThrow(() -> new NotFoundException("El viaje no existe."));
    }
}
