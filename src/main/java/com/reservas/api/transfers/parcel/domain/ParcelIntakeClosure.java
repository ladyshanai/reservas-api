package com.reservas.api.transfers.parcel.domain;

import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.slot.domain.Slot;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Mark on a departure that no longer takes new parcels (the trunk is full). */
@Entity
@Table(name = "parcel_intake_closure")
public class ParcelIntakeClosure extends TenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false, updatable = false)
    private Slot slot;

    protected ParcelIntakeClosure() {
    }

    public ParcelIntakeClosure(Slot slot) {
        this.slot = Objects.requireNonNull(slot, "slot");
    }

    public Slot getSlot() { return slot; }
}
