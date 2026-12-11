package com.reservas.api.transfers.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.transfers.domain.PassengerTransfer;
import com.reservas.api.transfers.repository.PassengerTransferRepository;

/**
 * Books seats on a fixed-price slot (door to door).
 * The slot row is locked during the transaction, so two customers can never take the same last seat.
 */
@Service
public class DoorToDoorBookingService {

    private final SlotRepository slots;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final RateService rates;
    private final Clock clock;

    public DoorToDoorBookingService(SlotRepository slots, OfferingRepository offerings, UserRepository users,
                                    BookingRepository bookings, PassengerTransferRepository transfers,
                                    RateService rates, Clock clock) {
        this.slots = slots;
        this.offerings = offerings;
        this.users = users;
        this.bookings = bookings;
        this.transfers = transfers;
        this.rates = rates;
        this.clock = clock;
    }

    @Transactional
    public Booking book(Long userId, DoorToDoorBooking request) {
        Slot slot = slots.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new NotFoundException("La salida no existe."));
        Offering offering = offerings.getActiveById(slot.getOffering().getId());
        if (offering.getPricingMode() != PricingMode.FIXED) {
            throw new BusinessRuleException("Este servicio no se reserva por salida con precio fijo.");
        }
        BigDecimal unitPrice = rates.priceOn(offering.getId(), slot.getDate());

        slot.bookSeats(request.seats(), LocalDateTime.now(clock));

        Booking booking = bookings.save(Booking.confirmed(users.getReferenceById(userId), offering, slot,
                request.seats(), unitPrice.multiply(BigDecimal.valueOf(request.seats()))));
        transfers.save(new PassengerTransfer(booking, request.originAddress(), request.destinationAddress(),
                request.flightCode()));
        return booking;
    }

    /** Data needed to book door to door, already validated by the web layer. */
    public record DoorToDoorBooking(Long slotId, int seats, String originAddress, String destinationAddress,
                                    String flightCode) {
    }
}
