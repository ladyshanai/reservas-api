package com.reservas.api.transfers.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        Offering base = requireBase(parcel);
        List<Slot> upcoming = slotQuery.upcomingSlots(base.getId(), from, to);
        if (upcoming.isEmpty()) {
            return upcoming;
        }
        LocalDate first = upcoming.getFirst().getDate();
        LocalDate last = upcoming.getLast().getDate();
        List<BlockedPeriod> blocked = blockedPeriods.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(last, first);
        Set<Long> closed = closures.findClosedSlotIdsBetween(first, last);
        return upcoming.stream()
                .filter(slot -> !closed.contains(slot.getId()))
                .filter(slot -> blocked.stream().noneMatch(period -> period.blocks(parcel.getId(), slot.getDate())))
                .toList();
    }

    /** Fails with the precise reason if a new parcel cannot travel on this departure. */
    public void requireAcceptsParcels(Offering parcel, Slot slot) {
        requireParcelDeparture(parcel, slot);
        slot.requireOpen(LocalDateTime.now(clock));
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
