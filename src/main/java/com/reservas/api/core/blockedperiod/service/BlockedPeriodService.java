package com.reservas.api.core.blockedperiod.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.web.dto.AffectedBookingResponse;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.slot.service.SlotGenerationService;

/**
 * Days without service. A block never cancels bookings silently: if there are bookings going on
 * in those days it is rejected with the list, and Carlos cancels them explicitly first.
 */
@Service
public class BlockedPeriodService {

    private final BlockedPeriodRepository blockedPeriods;
    private final OfferingAccess offerings;
    private final BookingRepository bookings;
    private final SlotRepository slots;
    private final SlotGenerationService generation;
    private final Clock clock;

    public BlockedPeriodService(BlockedPeriodRepository blockedPeriods, OfferingAccess offerings,
                                BookingRepository bookings, SlotRepository slots,
                                SlotGenerationService generation, Clock clock) {
        this.blockedPeriods = blockedPeriods;
        this.offerings = offerings;
        this.bookings = bookings;
        this.slots = slots;
        this.generation = generation;
        this.clock = clock;
    }

    /** Current and future blocks, without the ones of disabled services: they are back if the service is. */
    @Transactional(readOnly = true)
    public List<BlockedPeriod> listCurrent() {
        return blockedPeriods.findByEndDateGreaterThanEqualOrderByStartDate(LocalDate.now(clock)).stream()
                .filter(BlockedPeriodService::isInUse)
                .toList();
    }

    /** Bookings going on that would stop this block, to see them before trying it. Changes nothing. */
    @Transactional(readOnly = true)
    public List<Booking> affectedBookings(Long offeringId, LocalDate from, LocalDate to) {
        return activeBookings(newPeriod(offeringId, from, to, ""));
    }

    @Transactional
    public BlockedPeriod create(Long offeringId, LocalDate from, LocalDate to, String reason) {
        BlockedPeriod period = newPeriod(offeringId, from, to, reason);

        // Lock the slots first, so no booking can enter them while we check.
        List<Slot> affectedSlots = slots.findByDateBetweenForUpdate(from, to).stream()
                .filter(slot -> covers(period, slot))
                .toList();
        List<Booking> conflicts = activeBookings(period);
        if (!conflicts.isEmpty()) {
            throw new ConflictException("Hay reservas activas en esas fechas. Cancelá primero las salidas o viajes.",
                    Map.of("bookings", conflicts.stream().map(AffectedBookingResponse::from).toList()));
        }
        removeSlots(affectedSlots);
        return blockedPeriods.save(period);
    }

    /**
     * Removes the block and brings the slots of those days back: the empty ones, deleted when blocking, are
     * generated again; the cancelled ones that had bookings are reopened, unless another block still covers them.
     */
    @Transactional
    public void delete(Long periodId) {
        BlockedPeriod period = blockedPeriods.findById(periodId)
                .filter(BlockedPeriodService::isInUse)
                .orElseThrow(() -> new NotFoundException("El bloqueo no existe."));
        blockedPeriods.delete(period);
        blockedPeriods.flush();
        reopenSlots(period);
        generation.generateForCurrentCompany();
    }

    /** True too for the whole company. */
    private static boolean isInUse(BlockedPeriod period) {
        return period.getOffering() == null || period.getOffering().isOperational();
    }

    private BlockedPeriod newPeriod(Long offeringId, LocalDate from, LocalDate to, String reason) {
        if (from.isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("No se pueden bloquear días pasados.");
        }
        Offering offering = offeringId == null ? null : offerings.operational(offeringId);
        return new BlockedPeriod(offering, from, to, reason);
    }

    private List<Booking> activeBookings(BlockedPeriod period) {
        return bookings.findByDateBetweenAndStatusInOrderByDateAscId(period.getStartDate(), period.getEndDate(),
                        BookingStatus.active()).stream()
                .filter(booking -> affects(period, booking))
                .toList();
    }

    /** Empty slots are deleted (they come back if the block is removed); slots with history are cancelled. */
    private void removeSlots(List<Slot> affectedSlots) {
        LocalDateTime now = LocalDateTime.now(clock);
        for (Slot slot : affectedSlots) {
            if (slot.hasDeparted(now)) {
                continue;
            }
            if (bookings.existsBySlotId(slot.getId())) {
                slot.cancel();
            } else {
                slots.delete(slot);
            }
        }
    }

    private void reopenSlots(BlockedPeriod removed) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<BlockedPeriod> remaining = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(
                removed.getEndDate(), removed.getStartDate());
        slots.findByDateBetweenForUpdate(removed.getStartDate(), removed.getEndDate()).stream()
                .filter(slot -> slot.getStatus() == SlotStatus.CANCELLED && !slot.hasDeparted(now))
                .filter(slot -> covers(removed, slot) && remaining.stream().noneMatch(period -> covers(period, slot)))
                .forEach(Slot::reopen);
    }

    private static boolean covers(BlockedPeriod period, Slot slot) {
        return period.blocks(slot.getOffering().getId(), slot.getDate());
    }

    private static boolean affects(BlockedPeriod period, Booking booking) {
        boolean byOffering = period.blocks(booking.getOffering().getId(), booking.getDate());
        boolean bySlot = booking.getSlot() != null
                && period.blocks(booking.getSlot().getOffering().getId(), booking.getDate());
        return byOffering || bySlot;
    }
}
