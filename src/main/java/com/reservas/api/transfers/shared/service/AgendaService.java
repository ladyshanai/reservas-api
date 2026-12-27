package com.reservas.api.transfers.shared.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.slot.web.dto.AdminSlotResponse;
import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;
import com.reservas.api.transfers.doortodoor.repository.PassengerTransferRepository;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.exclusive.service.AdminExclusiveTripResponses;
import com.reservas.api.transfers.exclusive.web.dto.AdminExclusiveTripResponse;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.repository.ParcelIntakeClosureRepository;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;
import com.reservas.api.transfers.parcel.web.dto.AdminParcelResponse;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse.AgendaPassenger;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse.AgendaSlot;

/**
 * Everything Carlos needs for one working day: slots with passengers and parcels, and the exclusive trip.
 * Without the disabled services. A fixed number of queries whatever the amount of bookings (no N+1).
 */
@Service
public class AgendaService {

    /** Bookings shown in the agenda: going on or already done. Cancelled and rejected ones are left out. */
    private static final Set<BookingStatus> SHOWN = EnumSet.of(BookingStatus.REQUESTED, BookingStatus.QUOTED,
            BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED, BookingStatus.PICKED_UP, BookingStatus.COMPLETED);
    private static final Set<BookingStatus> SHOWN_EXCLUSIVE = EnumSet.of(BookingStatus.QUOTED,
            BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED, BookingStatus.COMPLETED);

    private final SlotRepository slots;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final ParcelRepository parcels;
    private final ExclusiveTripRepository exclusiveTrips;
    private final ParcelIntakeClosureRepository parcelClosures;
    private final AdminExclusiveTripResponses tripResponses;

    public AgendaService(SlotRepository slots, BookingRepository bookings, PassengerTransferRepository transfers,
                         ParcelRepository parcels, ExclusiveTripRepository exclusiveTrips,
                         ParcelIntakeClosureRepository parcelClosures, AdminExclusiveTripResponses tripResponses) {
        this.slots = slots;
        this.bookings = bookings;
        this.transfers = transfers;
        this.parcels = parcels;
        this.exclusiveTrips = exclusiveTrips;
        this.parcelClosures = parcelClosures;
        this.tripResponses = tripResponses;
    }

    @Transactional(readOnly = true)
    public AgendaResponse dayAgenda(LocalDate date) {
        List<Slot> daySlots = slots.findByDateOrderByDepartureTimeAscIdAsc(date);
        List<Booking> dayBookings = daySlots.isEmpty() ? List.of()
                : bookings.findBySlotIdInAndStatusInOrderById(daySlots.stream().map(Slot::getId).toList(), SHOWN);
        List<Long> bookingIds = dayBookings.stream().map(Booking::getId).toList();
        Map<Long, PassengerTransfer> transferByBooking = bookingIds.isEmpty() ? Map.of()
                : transfers.findByBookingIdIn(bookingIds).stream()
                        .collect(Collectors.toMap(t -> t.getBooking().getId(), Function.identity()));
        List<Parcel> dayParcels = bookingIds.isEmpty() ? List.of() : parcels.findByBookingIdInOrderById(bookingIds);
        Set<Long> closedToParcels = daySlots.isEmpty() ? Set.of() : parcelClosures.findClosedSlotIdsBetween(date, date);

        // Slots left over from a deactivated rule are only shown while someone travels on them.
        Set<Long> slotsInUse = dayBookings.stream().map(booking -> booking.getSlot().getId())
                .collect(Collectors.toSet());
        List<AgendaSlot> agendaSlots = daySlots.stream()
                .filter(slot -> slot.getOffering().isOperational())
                .filter(slot -> slot.isFromActiveRule() || slotsInUse.contains(slot.getId()))
                .map(slot -> new AgendaSlot(
                        AdminSlotResponse.from(slot),
                        slot.getOffering().getCode(),
                        slot.getOffering().getName(),
                        dayBookings.stream()
                                .filter(booking -> booking.getSlot().getId().equals(slot.getId()))
                                .filter(booking -> transferByBooking.containsKey(booking.getId()))
                                .map(booking -> passenger(booking, transferByBooking.get(booking.getId())))
                                .toList(),
                        dayParcels.stream()
                                .filter(parcel -> parcel.getBooking().getOffering().isOperational())
                                .filter(parcel -> parcel.getBooking().getSlot().getId().equals(slot.getId()))
                                .map(AdminParcelResponse::from)
                                .toList(),
                        closedToParcels.contains(slot.getId())))
                .toList();
        List<AdminExclusiveTripResponse> trips = tripResponses.of(
                exclusiveTrips.findByBookingDateAndBookingStatusInOrderById(date, SHOWN_EXCLUSIVE).stream()
                        .filter(trip -> trip.getBooking().getOffering().isOperational())
                        .toList());
        return new AgendaResponse(date, agendaSlots, trips);
    }

    private static AgendaPassenger passenger(Booking booking, PassengerTransfer transfer) {
        return new AgendaPassenger(booking.getId(), booking.getCode(), booking.getStatus(), booking.getSeats(),
                CustomerResponse.from(booking.getCustomer()), transfer.getOriginAddress(),
                transfer.getDestinationAddress(), transfer.getFlightCode());
    }
}
