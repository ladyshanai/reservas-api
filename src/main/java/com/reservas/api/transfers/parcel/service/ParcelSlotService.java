package com.reservas.api.transfers.parcel.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.calendar.CalendarDay;
import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;
import com.reservas.api.core.blockedperiod.repository.BlockedPeriodRepository;
import com.reservas.api.core.blockedperiod.service.ClosedDays;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.service.SlotQueryService;
import com.reservas.api.transfers.parcel.repository.ParcelIntakeClosureRepository;
import com.reservas.api.transfers.shared.TransferOfferings;

/**
 * Which departures take parcels: those of another service (they travel in the trunk with its passengers) or their own,
 * as the company chose. Seats do not matter: only a blocked day or a closure by the company stops them.
 */
@Service
public class ParcelSlotService {

    private final OfferingAccess offerings;
    private final SlotQueryService slotQuery;
    private final BlockedPeriodRepository blockedPeriods;
    private final ParcelIntakeClosureRepository closures;
    private final ClosedDays closedDays;
    private final Clock clock;

    public ParcelSlotService(OfferingAccess offerings, SlotQueryService slotQuery,
                             BlockedPeriodRepository blockedPeriods, ParcelIntakeClosureRepository closures,
                             ClosedDays closedDays, Clock clock) {
        this.offerings = offerings;
        this.slotQuery = slotQuery;
        this.blockedPeriods = blockedPeriods;
        this.closures = closures;
        this.closedDays = closedDays;
        this.clock = clock;
    }

    private Offering parcelOffering() {
        return offerings.enabled(TransferOfferings.PARCEL);
    }

    /** For a new parcel: neither parcels nor the departures they travel on can be closed meanwhile. */
    Offering holdParcelOffering() {
        Offering parcel = offerings.holdEnabled(parcelOffering());
        if (parcel.getBaseOffering() != null) {
            offerings.holdEnabled(parcel.getBaseOffering());
        }
        return parcel;
    }

    /**
     * Upcoming departures that carry parcels, full of passengers or not, also those the company closed to new ones.
     * Blocked days are left out.
     */
    @Transactional(readOnly = true)
    public List<ParcelDeparture> departures(LocalDate from, LocalDate to) {
        Offering parcel = parcelOffering();
        List<Slot> upcoming = slotQuery.upcomingSlots(departuresOf(parcel).getId(), from, to);
        Intake intake = intakeFor(parcel, upcoming);
        return upcoming.stream()
                .filter(slot -> !intake.isBlocked(slot))
                .map(slot -> new ParcelDeparture(slot, intake.takesParcels(slot)))
                .toList();
    }

    /** takesParcels: false when the company closed it to new ones. */
    public record ParcelDeparture(Slot slot, boolean takesParcels) {
    }

    /**
     * Days with departures that carry parcels: AVAILABLE if one still takes them, FULL if the company
     * closed all of them. Blocked days are CLOSED, not "full".
     */
    @Transactional(readOnly = true)
    public List<CalendarDay> calendar(DateRange range) {
        Offering parcel = parcelOffering();
        Offering departures = departuresOf(parcel);
        List<Slot> upcoming = slotQuery.upcomingSlots(departures.getId(), range.from(), range.to());
        Intake intake = intakeFor(parcel, upcoming);
        List<Slot> withService = upcoming.stream().filter(slot -> !intake.isBlocked(slot)).toList();
        return CalendarDay.withClosed(CalendarDay.summarize(withService, Slot::getDate, intake::takesParcels),
                closedDays.in(range, List.of(parcel, departures)));
    }

    private Intake intakeFor(Offering parcel, List<Slot> slots) {
        if (slots.isEmpty()) {
            return new Intake(parcel.getId(), List.of(), Set.of());
        }
        LocalDate first = slots.getFirst().getDate();
        LocalDate last = slots.getLast().getDate();
        return new Intake(parcel.getId(),
                blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(last, first),
                closures.findClosedSlotIdsBetween(first, last));
    }

    /** Blocked periods and closures that apply to a set of departures, loaded once. */
    private record Intake(Long parcelOfferingId, List<BlockedPeriod> blocked, Set<Long> closedSlotIds) {

        boolean isBlocked(Slot slot) {
            return blocked.stream().anyMatch(period -> period.blocks(parcelOfferingId, slot.getDate()));
        }

        boolean takesParcels(Slot slot) {
            return !isBlocked(slot) && !closedSlotIds.contains(slot.getId());
        }
    }

    /** Fails with the precise reason if a new parcel cannot travel on this departure. */
    public void requireAcceptsParcels(Offering parcel, Slot slot) {
        requireParcelDeparture(parcel, slot);
        slot.requireTakesNewBookings(LocalDateTime.now(clock));
        boolean blocked = blockedPeriods
                .findByStartDateLessThanEqualAndEndDateGreaterThanEqual(slot.getDate(), slot.getDate()).stream()
                .anyMatch(period -> period.blocks(parcel.getId(), slot.getDate()));
        if (blocked) {
            throw new BusinessRuleException("Ese día no se reciben paquetes.");
        }
        if (closures.existsBySlotId(slot.getId())) {
            throw new BusinessRuleException("Esa salida ya no recibe paquetes.");
        }
    }

    public void requireParcelDeparture(Offering parcel, Slot slot) {
        if (!departuresOf(parcel).getId().equals(slot.getOffering().getId())) {
            throw new BusinessRuleException("Esa salida no lleva paquetes.");
        }
    }

    private static Offering departuresOf(Offering parcel) {
        return parcel.getBaseOffering() == null ? parcel : parcel.getBaseOffering();
    }
}
