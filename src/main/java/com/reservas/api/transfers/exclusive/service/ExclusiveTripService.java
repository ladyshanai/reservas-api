package com.reservas.api.transfers.exclusive.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.calendar.CalendarDay;
import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingCancelled;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.core.booking.service.BookingIntake;
import com.reservas.api.core.booking.service.PaymentDeadline;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.CompanyBookingRules;
import com.reservas.api.core.company.service.CompanyPaymentMethods;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.offering.service.SoldRoutes;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip.TripDetails;
import com.reservas.api.transfers.exclusive.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.exclusive.service.ExclusiveTripCalendar.AvailableDay;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.CustomerBookingService;
import com.reservas.api.transfers.shared.service.NewBooking;

/** Customer side of exclusive trips: free days, book at the fixed price (the day becomes taken), cancel. */
@Service
public class ExclusiveTripService {

    private final ExclusiveTripRepository trips;
    private final BookingRepository bookings;
    private final OfferingAccess offerings;
    private final BookingIntake intake;
    private final ExclusiveTripCalendar calendar;
    private final SoldRoutes soldRoutes;
    private final RateService rates;
    private final PaymentDeadline deadline;
    private final CompanyPaymentMethods paymentMethods;
    private final CompanyBookingRules rules;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ExclusiveTripService(ExclusiveTripRepository trips, BookingRepository bookings,
                                OfferingAccess offerings, BookingIntake intake,
                                ExclusiveTripCalendar calendar, SoldRoutes soldRoutes, RateService rates,
                                PaymentDeadline deadline, CompanyPaymentMethods paymentMethods,
                                CompanyBookingRules rules,
                                ApplicationEventPublisher events, Clock clock) {
        this.trips = trips;
        this.bookings = bookings;
        this.offerings = offerings;
        this.intake = intake;
        this.calendar = calendar;
        this.soldRoutes = soldRoutes;
        this.rates = rates;
        this.deadline = deadline;
        this.paymentMethods = paymentMethods;
        this.rules = rules;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AvailableDay> availableDays(LocalDate from, LocalDate to) {
        return calendar.availableDays(offering(), from, to);
    }

    /** Month view for the booking page: free days and days already taken. */
    @Transactional(readOnly = true)
    public List<CalendarDay> calendar(DateRange range) {
        return calendar.calendar(offering(), range);
    }

    /** What the customer can choose; empty if the company offers none, and then nothing has to be chosen. */
    @Transactional(readOnly = true)
    public List<Route> routes() {
        return soldRoutes.onRequest();
    }

    /**
     * Price per trip: the rate of its route in force on the trip date. The day is held while the customer pays.
     *
     * @param chosen how they will pay; null if there was nothing to choose
     */
    @Transactional
    public CustomerBooking book(NewBooking newBooking, TripDetails details, @Nullable PaymentMethod chosen) {
        Offering offering = offerings.holdEnabled(offering());
        LocalDateTime departure = details.date().atTime(details.requestedTime());
        calendar.requireAvailable(offering, departure, details.passengers());
        Route route = requireOffered(details.routeId());
        BigDecimal price = rates.priceOn(offering.getId(), details.routeId(), details.date());
        PaymentMethod method = paymentMethods.choose(chosen);
        String code = intake.admit(newBooking.customer(), newBooking.network());
        Booking booking = bookings.save(
                Booking.awaitingPaymentOn(code, newBooking.customer(), offering, details.date(), price,
                        deadline.forCustomer(method, departure)).requestedAs(newBooking.requestId())
                        .toBePaidWith(method)
                        .withCancellationNotice(rules.current().cancellationNoticeHours()));
        ExclusiveTrip trip;
        try {
            trip = trips.saveAndFlush(new ExclusiveTrip(booking, route, details));
        } catch (DataIntegrityViolationException e) {
            // Another customer booked the same day at the same time: the database kept only one.
            throw new ConflictException("Ese día ya tiene un viaje exclusivo confirmado.");
        }
        events.publishEvent(BookingCreated.of(booking, newBooking.notifyBy()));
        return CustomerBooking.of(trip);
    }

    /** The customer can only cancel. Runs inside the caller's transaction (see CustomerBookingService). */
    public void changeStatus(ExclusiveTrip trip, BookingStatus newStatus) {
        if (newStatus != BookingStatus.CANCELLED) {
            throw new BusinessRuleException("Solo se puede cancelar la reserva.");
        }
        if (!trip.departure().isAfter(LocalDateTime.now(clock))) {
            throw new BusinessRuleException("El viaje ya empezó: no se puede cancelar.");
        }
        trip.cancel();
        events.publishEvent(BookingCancelled.of(trip.getBooking()));
    }

    /** One the company does not offer here answers the same as one that does not exist. */
    private @Nullable Route requireOffered(@Nullable Long routeId) {
        List<Route> offered = soldRoutes.onRequest();
        if (routeId == null) {
            if (!offered.isEmpty()) {
                throw new BusinessRuleException("Elegí el recorrido.");
            }
            return null;
        }
        return offered.stream().filter(route -> route.getId().equals(routeId)).findFirst()
                .orElseThrow(() -> new NotFoundException("El recorrido no está disponible."));
    }

    private Offering offering() {
        return offerings.enabled(TransferOfferings.EXCLUSIVE);
    }
}
