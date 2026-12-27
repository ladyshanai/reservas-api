package com.reservas.api.transfers.parcel.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;

/** Company side of parcels: review requests, quote, and follow the delivery. */
@Service
public class AdminParcelService {

    private final ParcelRepository parcels;

    public AdminParcelService(ParcelRepository parcels) {
        this.parcels = parcels;
    }

    /** All parcels of the company, or only those in the given status. */
    @Transactional(readOnly = true)
    public List<Parcel> list(BookingStatus status) {
        List<Parcel> result = status == null
                ? parcels.findAllByOrderByBookingDateAscIdAsc()
                : parcels.findByBookingStatusOrderByBookingDateAscIdAsc(status);
        result.forEach(parcel -> parcel.getPhotos().size());
        return result;
    }

    @Transactional(readOnly = true)
    public Parcel get(Long parcelId) {
        Parcel parcel = find(parcelId);
        parcel.getPhotos().size();
        return parcel;
    }

    @Transactional
    public Parcel quote(Long parcelId, BigDecimal price) {
        Parcel parcel = find(parcelId);
        parcel.getBooking().quote(price);
        parcel.getPhotos().size();
        return parcel;
    }

    /** Picked up (PICKED_UP), delivered (COMPLETED), rejected (REJECTED) or cancelled (CANCELLED). */
    @Transactional
    public Parcel changeStatus(Long parcelId, BookingStatus newStatus) {
        Parcel parcel = find(parcelId);
        Booking booking = parcel.getBooking();
        switch (newStatus) {
            case PICKED_UP -> booking.markPickedUp();
            case COMPLETED -> booking.markDelivered();
            case REJECTED -> booking.reject();
            case CANCELLED -> cancelConfirmed(booking);
            default -> throw new BusinessRuleException("Solo se puede marcar retirado, entregado, rechazado o cancelado.");
        }
        parcel.getPhotos().size();
        return parcel;
    }

    /**
     * Unlike the customer, the company may also cancel after the departure: it is the only way to close
     * a parcel that was never picked up. Requests and quotes are rejected instead.
     */
    private static void cancelConfirmed(Booking booking) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("Solo se puede cancelar un envío confirmado que todavía no se retiró.");
        }
        booking.cancel();
    }

    private Parcel find(Long parcelId) {
        return parcels.findWithCustomerById(parcelId)
                .orElseThrow(() -> new NotFoundException("El paquete no existe."));
    }
}
