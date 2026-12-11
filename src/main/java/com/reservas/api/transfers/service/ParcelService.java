package com.reservas.api.transfers.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.Parcel.ParcelDetails;
import com.reservas.api.transfers.repository.ParcelRepository;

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
    private final UserRepository users;
    private final Clock clock;

    public ParcelService(ParcelRepository parcels, BookingRepository bookings, SlotRepository slots,
                         ParcelSlotService parcelSlots, UserRepository users, Clock clock) {
        this.parcels = parcels;
        this.bookings = bookings;
        this.slots = slots;
        this.parcelSlots = parcelSlots;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public Parcel request(Long userId, Long slotId, ParcelDetails details) {
        Offering parcelOffering = parcelSlots.parcelOffering();
        Slot slot = slots.findById(slotId).orElseThrow(() -> new NotFoundException("La salida no existe."));
        parcelSlots.requireAcceptsParcels(parcelOffering, slot);
        Booking booking = bookings.save(Booking.requested(users.getReferenceById(userId), parcelOffering, slot));
        return parcels.save(new Parcel(booking, details));
    }

    @Transactional(readOnly = true)
    public List<Parcel> listOwn(Long userId) {
        List<Parcel> own = parcels.findByBookingUserIdOrderByIdDesc(userId);
        own.forEach(parcel -> parcel.getPhotos().size()); // loads the photo ids (batched) inside the transaction
        return own;
    }

    @Transactional(readOnly = true)
    public Parcel getOwn(Long parcelId, Long userId) {
        Parcel parcel = findOwn(parcelId, userId);
        parcel.getPhotos().size();
        return parcel;
    }

    /** The customer accepts (CONFIRMED) or rejects (REJECTED) the quote, or cancels (CANCELLED). */
    @Transactional
    public Parcel changeStatus(Long parcelId, Long userId, BookingStatus newStatus) {
        Parcel parcel = findOwn(parcelId, userId);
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
        parcel.getPhotos().size();
        return parcel;
    }

    private Parcel findOwn(Long parcelId, Long userId) {
        return parcels.findByIdAndBookingUserId(parcelId, userId)
                .orElseThrow(() -> new NotFoundException("El paquete no existe."));
    }
}
