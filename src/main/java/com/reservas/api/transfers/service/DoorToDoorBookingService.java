package com.reservas.api.transfers.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.core.booking.service.BookingIntake;
import com.reservas.api.core.booking.service.PaymentDeadline;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.domain.PassengerTransfer;
import com.reservas.api.transfers.repository.PassengerTransferRepository;

/**
 * Books seats on a fixed-price slot (door to door). The booking waits for its payment holding the seats.
 * The slot row is locked during the transaction, so two customers can never take the same last seat.
 */
@Service
public class DoorToDoorBookingService {

    private final SlotRepository slots;
    private final OfferingRepository offerings;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final BookingIntake intake;
    private final RateService rates;
    private final PaymentDeadline deadline;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public DoorToDoorBookingService(SlotRepository slots, OfferingRepository offerings, BookingRepository bookings,
                                    PassengerTransferRepository transfers, BookingIntake intake, RateService rates,
                                    PaymentDeadline deadline, ApplicationEventPublisher events,
                                    Clock clock) {
        this.slots = slots;
        this.offerings = offerings;
        this.bookings = bookings;
        this.transfers = transfers;
        this.intake = intake;
        this.rates = rates;
        this.deadline = deadline;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public CustomerBooking book(NewBooking newBooking, DoorToDoorBooking request) {
        Slot slot = slots.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new NotFoundException("La salida no existe."));
        Offering offering = offerings.getActiveById(slot.getOffering().getId());
        if (offering.getPricingMode() != PricingMode.FIXED) {
            throw new BusinessRuleException("Este servicio no se reserva por salida con precio fijo.");
        }
        BigDecimal unitPrice = rates.priceOn(offering.getId(), slot.getDate());
        String code = intake.admit(newBooking.customer(), newBooking.clientIp());

        slot.bookSeats(request.seats(), LocalDateTime.now(clock));

        // The seats stay taken while the customer pays; unpaid in time they are given back.
        Booking booking = bookings.save(Booking.awaitingPayment(code, newBooking.customer(), offering, slot,
                request.seats(), unitPrice.multiply(BigDecimal.valueOf(request.seats())), deadline.fromNow()));
        PassengerTransfer transfer = transfers.save(new PassengerTransfer(booking, request.originAddress(),
                request.destinationAddress(), request.flightCode()));
        events.publishEvent(BookingCreated.of(booking, newBooking.notifyBy()));
        return CustomerBooking.of(transfer);
    }

    /** Data needed to book door to door, already validated by the web layer. */
    public record DoorToDoorBooking(Long slotId, int seats, String originAddress, String destinationAddress,
                                    String flightCode) {
    }
}
