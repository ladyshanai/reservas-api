package com.reservas.api.transfers.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.domain.ParcelIntakeClosure;
import com.reservas.api.transfers.repository.ParcelIntakeClosureRepository;

/** The company stops or resumes taking new parcels on a departure. Parcels already requested are kept. */
@Service
public class AdminParcelIntakeService {

    private final SlotRepository slots;
    private final ParcelIntakeClosureRepository closures;
    private final ParcelSlotService parcelSlots;

    public AdminParcelIntakeService(SlotRepository slots, ParcelIntakeClosureRepository closures,
                                    ParcelSlotService parcelSlots) {
        this.slots = slots;
        this.closures = closures;
        this.parcelSlots = parcelSlots;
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
        parcelSlots.requireParcelDeparture(parcelSlots.parcelOffering(), slot);
        return slot;
    }
}
