package com.reservas.api.transfers.parcel.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.parcel.domain.ParcelIntakeClosure;
import com.reservas.api.transfers.parcel.repository.ParcelIntakeClosureRepository;
import com.reservas.api.transfers.shared.TransferOfferings;

/** The company stops or resumes taking new parcels on a departure. Parcels already requested are kept. */
@Service
public class AdminParcelIntakeService {

    private final SlotRepository slots;
    private final ParcelIntakeClosureRepository closures;
    private final ParcelSlotService parcelSlots;
    private final OfferingAccess offerings;

    public AdminParcelIntakeService(SlotRepository slots, ParcelIntakeClosureRepository closures,
                                    ParcelSlotService parcelSlots, OfferingAccess offerings) {
        this.slots = slots;
        this.closures = closures;
        this.parcelSlots = parcelSlots;
        this.offerings = offerings;
    }

    /** Idempotent: closing a closed departure changes nothing. */
    @Transactional
    public void close(Long slotId) {
        Slot slot = findParcelDeparture(slotId);
        if (!closures.existsBySlotId(slot.getId())) {
            closures.save(new ParcelIntakeClosure(slot));
        }
    }

    /** Idempotent: reopening an open departure changes nothing. */
    @Transactional
    public void reopen(Long slotId) {
        closures.deleteBySlotId(findParcelDeparture(slotId).getId());
    }

    private Slot findParcelDeparture(Long slotId) {
        Slot slot = slots.findById(slotId).orElseThrow(() -> new NotFoundException("La salida no existe."));
        parcelSlots.requireParcelDeparture(offerings.operational(TransferOfferings.PARCEL), slot);
        return slot;
    }
}
