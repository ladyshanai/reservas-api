package com.reservas.api.transfers.parcel.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.core.booking.service.BookingIntake;
import com.reservas.api.core.company.service.CompanyBookingRules;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.domain.Parcel.ParcelDetails;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.CustomerBookingService;
import com.reservas.api.transfers.shared.service.NewBooking;

/**
 * Customer side of parcels: request on an existing departure, answer the quote, cancel.
 * Parcels travel in the trunk, so they never take seats.
 */
@Service
public class ParcelService {

    private final ParcelRepository parcels;
    private final BookingRepository bookings;
    private final SlotRepository slots;
    private final ParcelSlotService parcelSlots;
    private final BookingIntake intake;
    private final CompanyBookingRules rules;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ParcelService(ParcelRepository parcels, BookingRepository bookings, SlotRepository slots,
                         ParcelSlotService parcelSlots, BookingIntake intake, CompanyBookingRules rules,
                         ApplicationEventPublisher events, Clock clock) {
        this.parcels = parcels;
        this.bookings = bookings;
        this.slots = slots;
        this.parcelSlots = parcelSlots;
        this.intake = intake;
        this.rules = rules;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public CustomerBooking request(NewBooking newBooking, Long slotId, ParcelDetails details) {
        Offering parcelOffering = parcelSlots.holdParcelOffering();
        Slot slot = slots.findById(slotId).orElseThrow(() -> new NotFoundException("La salida no existe."));
        parcelSlots.requireAcceptsParcels(parcelOffering, slot);
        String code = intake.admit(newBooking.customer(), newBooking.network());
        Booking booking = bookings.save(Booking.requested(code, newBooking.customer(), parcelOffering, slot)
                .requestedAs(newBooking.requestId())
                .withCancellationNotice(rules.current().cancellationNoticeHours()));
        Parcel parcel = parcels.save(new Parcel(booking, details));
        events.publishEvent(BookingCreated.of(booking, newBooking.notifyBy()));
        return CustomerBooking.of(parcel);
    }

    /**
     * The customer accepts (CONFIRMED) or rejects (REJECTED) the quote, or cancels (CANCELLED).
     * Runs inside the caller's transaction (see CustomerBookingService).
     */
    public void changeStatus(Parcel parcel, BookingStatus newStatus) {
        Booking booking = parcel.getBooking();
        switch (newStatus) {
            case CONFIRMED -> {
                booking.getSlot().requireOpen(LocalDateTime.now(clock));
                booking.acceptQuote();
            }
            case REJECTED -> booking.reject();
            case CANCELLED -> {
                if (booking.getSlot().hasDeparted(LocalDateTime.now(clock))) {
                    throw new BusinessRuleException("La salida ya partió: no se puede cancelar.");
                }
                booking.cancel();
            }
            default -> throw new BusinessRuleException("Solo se puede aceptar o rechazar la cotización, o cancelar.");
        }
    }
}
