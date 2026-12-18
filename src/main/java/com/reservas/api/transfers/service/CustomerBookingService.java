package com.reservas.api.transfers.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.core.booking.service.BookingService;
import com.reservas.api.transfers.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.repository.ParcelRepository;
import com.reservas.api.transfers.repository.PassengerTransferRepository;

/**
 * A customer without an account manages their booking with its code and phone:
 * look it up, cancel it, or answer a quote. Each kind keeps its own rules.
 */
@Service
public class CustomerBookingService {

    private final BookingLookup lookup;
    private final PassengerTransferRepository transfers;
    private final ParcelRepository parcels;
    private final ExclusiveTripRepository trips;
    private final BookingService seatBookings;
    private final ParcelService parcelService;
    private final ExclusiveTripService tripService;

    public CustomerBookingService(BookingLookup lookup, PassengerTransferRepository transfers,
                                  ParcelRepository parcels, ExclusiveTripRepository trips,
                                  BookingService seatBookings, ParcelService parcelService,
                                  ExclusiveTripService tripService) {
        this.lookup = lookup;
        this.transfers = transfers;
        this.parcels = parcels;
        this.trips = trips;
        this.seatBookings = seatBookings;
        this.parcelService = parcelService;
        this.tripService = tripService;
    }

    @Transactional(readOnly = true)
    public CustomerBooking find(BookingAccess access) {
        return details(lookup.find(access.code(), access.phone(), access.clientIp()));
    }

    @Transactional
    public CustomerBooking changeStatus(BookingAccess access, BookingStatus newStatus) {
        CustomerBooking found = find(access);
        switch (found.kind()) {
            case PARCEL -> parcelService.changeStatus(found.parcel(), newStatus);
            case EXCLUSIVE_TRIP -> tripService.changeStatus(found.exclusiveTrip(), newStatus);
            case DOOR_TO_DOOR -> {
                if (newStatus != BookingStatus.CANCELLED) {
                    throw new BusinessRuleException("Solo se puede cancelar la reserva.");
                }
                seatBookings.cancelSeats(found.booking());
            }
        }
        return found;
    }

    private CustomerBooking details(Booking booking) {
        return parcels.findByBookingId(booking.getId())
                .map(parcel -> {
                    parcel.getPhotos().size(); // loads the photo ids inside the transaction
                    return CustomerBooking.of(parcel);
                })
                .or(() -> trips.findByBookingId(booking.getId()).map(CustomerBooking::of))
                .or(() -> transfers.findByBookingId(booking.getId()).map(CustomerBooking::of))
                .orElseThrow(() -> new IllegalStateException("Booking " + booking.getId() + " has no details"));
    }

    /** What proves the booking is yours: its code and your phone. The IP limits failed attempts. */
    public record BookingAccess(String code, String phone, String clientIp) {
    }
}
