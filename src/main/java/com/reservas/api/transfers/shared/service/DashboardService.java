package com.reservas.api.transfers.shared.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.service.PaymentAccounts;
import com.reservas.api.payment.service.PaymentSummaries;
import com.reservas.api.transfers.doortodoor.domain.BookedDay;
import com.reservas.api.transfers.doortodoor.repository.PassengerTransferRepository;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.exclusive.web.dto.ExclusiveTripResponse;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse.AgendaSlot;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.Departure;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.DirectPayment;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.OfferingRef;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.Pending;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.Today;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse.Trip;

/**
 * Summary for the home page of the panel. Read only. Today comes from the agenda, so both screens always
 * agree; the pending work is counted in the database, a fixed number of queries whatever the bookings.
 */
@Service
public class DashboardService {

    /** Enough to act on today: the rest shows up as these are recorded. */
    private static final Limit DIRECT_PAYMENTS = Limit.of(5);

    private final AgendaService agenda;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final ParcelRepository parcels;
    private final ExclusiveTripRepository exclusiveTrips;
    private final RateService rates;
    private final PaymentSummaries payments;
    private final PaymentAccounts accounts;
    private final Clock clock;

    public DashboardService(AgendaService agenda, BookingRepository bookings, PassengerTransferRepository transfers,
                            ParcelRepository parcels, ExclusiveTripRepository exclusiveTrips, RateService rates,
                            PaymentSummaries payments, PaymentAccounts accounts, Clock clock) {
        this.agenda = agenda;
        this.bookings = bookings;
        this.transfers = transfers;
        this.parcels = parcels;
        this.exclusiveTrips = exclusiveTrips;
        this.rates = rates;
        this.payments = payments;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse summary() {
        LocalDate today = LocalDate.now(clock);
        return new DashboardResponse(today, today(agenda.dayAgenda(today)), pending(today));
    }

    private static Today today(AgendaResponse agenda) {
        List<AgendaSlot> active = agenda.slots().stream()
                .filter(item -> item.slot().status() == SlotStatus.ACTIVE)
                .toList();
        List<ExclusiveTripResponse> trips = agenda.exclusiveTrips().stream()
                .map(item -> item.trip())
                .filter(trip -> isPaid(trip.status()))
                .toList();
        int passengers = active.stream()
                .flatMap(item -> item.passengers().stream())
                .filter(passenger -> isPaid(passenger.status()))
                .mapToInt(passenger -> passenger.seats())
                .sum();
        int tripPassengers = trips.stream().mapToInt(ExclusiveTripResponse::passengers).sum();
        return new Today(active.size() + trips.size(), passengers + tripPassengers,
                agenda.slots().stream()
                        .map(item -> new Departure(item.slot(), item.offeringCode(), item.offeringName()))
                        .toList(),
                trips.stream().map(DashboardService::trip).toList());
    }

    /** A trip already done today still counts as one of the day. */
    private static boolean isPaid(BookingStatus status) {
        return status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED;
    }

    private static Trip trip(ExclusiveTripResponse trip) {
        return new Trip(trip.id(), trip.agreedTime() != null ? trip.agreedTime() : trip.requestedTime(),
                trip.passengers(), trip.originAddress(), trip.destinationAddress());
    }

    private Pending pending(LocalDate today) {
        List<BookedDay> unpaidDays = transfers.countBookingsByDay(BookingStatus.PENDING_PAYMENT);
        List<BookedDay> refundDays = transfers.countPaymentsByDay(PaymentStatus.TO_REFUND);
        List<BookedDay> cancelledPaidDays = transfers.countCancelledAndPaidByDay(payments.onlineProvider());
        return new Pending(
                parcels.countByBookingStatus(BookingStatus.REQUESTED),
                bookingsIn(unpaidDays),
                firstOf(unpaidDays),
                exclusiveTrips.countByBookingStatus(BookingStatus.PENDING_PAYMENT),
                bookingsIn(refundDays),
                firstOf(refundDays),
                exclusiveTrips.countByPaymentStatus(PaymentStatus.TO_REFUND),
                bookingsIn(cancelledPaidDays),
                firstOf(cancelledPaidDays),
                exclusiveTrips.countCancelledAndPaid(payments.onlineProvider()),
                parcels.countByBookingStatusAndBookingDateBefore(BookingStatus.CONFIRMED, today),
                parcels.countByBookingStatusAndBookingDateBefore(BookingStatus.PICKED_UP, today),
                exclusiveTrips.countByBookingStatusAndBookingDateBefore(BookingStatus.CONFIRMED, today),
                exclusiveTrips.countByBookingStatus(BookingStatus.REQUESTED),
                rates.offeringsWithoutCurrentRate().stream().map(OfferingRef::from).toList(),
                bookings.findAwaitingDirectPayment(clock.instant(), DIRECT_PAYMENTS).stream()
                        .map(DirectPayment::from).toList(),
                accounts.needsReconnection());
    }

    private static long bookingsIn(List<BookedDay> days) {
        return days.stream().mapToLong(BookedDay::bookings).sum();
    }

    private static @Nullable LocalDate firstOf(List<BookedDay> days) {
        return days.isEmpty() ? null : days.getFirst().date();
    }
}
