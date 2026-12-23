package com.reservas.api.transfers.service;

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
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.service.SlotQueryService;
import com.reservas.api.transfers.repository.ParcelIntakeClosureRepository;

/**
 * Which departures take parcels. Parcels travel in the trunk of the door-to-door departures,
 * so seats do not matter: only a blocked day or a closure by the company stops them.
 */
@Service
public class ParcelSlotService {

    /** Code of the parcel offering (module data, see V2). */
    static final String PARCEL_OFFERING_CODE = "PARCEL";

    private final OfferingRepository offerings;
    private final SlotQueryService slotQuery;
    private final BlockedPeriodRepository blockedPeriods;
    private final ParcelIntakeClosureRepository closures;
    private final Clock clock;

    public ParcelSlotService(OfferingRepository offerings, SlotQueryService slotQuery,
                             BlockedPeriodRepository blockedPeriods, ParcelIntakeClosureRepository closures,
                             Clock clock) {
        this.offerings = offerings;
        this.slotQuery = slotQuery;
        this.blockedPeriods = blockedPeriods;
        this.closures = closures;
        this.clock = clock;
    }

    public Offering parcelOffering() {
        return offerings.getActiveByCode(PARCEL_OFFERING_CODE);
    }

    /** Upcoming departures that still take parcels, full of passengers or not. */
    @Transactional(readOnly = true)
    public List<Slot> openSlots(LocalDate from, LocalDate to) {
        Offering parcel = parcelOffering();
        List<Slot> upcoming = slotQuery.upcomingSlots(requireBase(parcel).getId(), from, to);
        Intake intake = intakeFor(parcel, upcoming);
        return upcoming.stream().filter(intake::takesParcels).toList();
    }

    /**
     * Days with departures that carry parcels: AVAILABLE if one still takes them, FULL if the company
     * closed all of them. Blocked days are left out (there is no service, they are not "full").
     */
    @Transactional(readOnly = true)
    public List<CalendarDay> calendar(DateRange range) {
        Offering parcel = parcelOffering();
        List<Slot> upcoming = slotQuery.upcomingSlots(requireBase(parcel).getId(), range.from(), range.to());
        Intake intake = intakeFor(parcel, upcoming);
        List<Slot> withService = upcoming.stream().filter(slot -> !intake.isBlocked(slot)).toList();
        return CalendarDay.summarize(withService, Slot::getDate, intake::takesParcels);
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

    /** Parcels only travel on the departures of their base offering (door to door). */
    public void requireParcelDeparture(Offering parcel, Slot slot) {
        if (!requireBase(parcel).getId().equals(slot.getOffering().getId())) {
            throw new BusinessRuleException("Los paquetes solo viajan en las salidas del puerta a puerta.");
        }
    }

    private static Offering requireBase(Offering parcel) {
        Offering base = parcel.getBaseOffering();
        if (base == null) {
            throw new BusinessRuleException("Los paquetes solo viajan en las salidas del puerta a puerta.");
        }
        return base;
    }
}
