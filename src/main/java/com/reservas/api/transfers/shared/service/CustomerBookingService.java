package com.reservas.api.transfers.shared.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingService;
import com.reservas.api.core.bookingaccess.service.BookingAccesses;
import com.reservas.api.transfers.doortodoor.repository.PassengerTransferRepository;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.exclusive.service.ExclusiveTripService;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;
import com.reservas.api.transfers.parcel.service.ParcelService;

/**
 * A customer without an account manages their booking from a browser that has access to it:
 * look it up, cancel it, or answer a quote. Each kind keeps its own rules.
 */
@Service
public class CustomerBookingService {

    private final BookingAccesses accesses;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final ParcelRepository parcels;
    private final ExclusiveTripRepository trips;
    private final BookingService seatBookings;
    private final ParcelService parcelService;
    private final ExclusiveTripService tripService;
    private final Clock clock;

    public CustomerBookingService(BookingAccesses accesses, BookingRepository bookings,
                                  PassengerTransferRepository transfers, ParcelRepository parcels,
                                  ExclusiveTripRepository trips,
                                  BookingService seatBookings, ParcelService parcelService,
                                  ExclusiveTripService tripService, Clock clock) {
        this.accesses = accesses;
        this.bookings = bookings;
        this.transfers = transfers;
        this.parcels = parcels;
        this.trips = trips;
        this.seatBookings = seatBookings;
        this.parcelService = parcelService;
        this.tripService = tripService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CustomerBooking find(String code, @Nullable String browserKey) {
        return details(accesses.require(code, browserKey));
    }

    /** For the panel: the booking that request already made, if any and for the same customer. */
    @Transactional(readOnly = true)
    public Optional<CustomerBooking> findMadeBy(UUID requestId, Customer customer) {
        return bookings.findByRequestId(requestId)
                .filter(booking -> booking.getCustomer().getPhone().equals(customer.getPhone()))
                .map(this::details);
    }

    @Transactional
    public CustomerBooking changeStatus(String code, @Nullable String browserKey, BookingStatus newStatus) {
        CustomerBooking found = find(code, browserKey);
        if (newStatus == BookingStatus.CANCELLED) {
            found.booking().requireWithinCancellationNotice(found.departure(), LocalDateTime.now(clock));
        }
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
}
