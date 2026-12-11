-- =====================================================================
-- V7 - Transfers module: departures that no longer take parcels.
-- The company closes a departure when the trunk is full; parcels already
-- requested keep going. Lives in the transfers module: core slots know
-- nothing about parcels.
-- =====================================================================

CREATE TABLE parcel_intake_closure (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id  BIGINT       NOT NULL REFERENCES company (id),
    slot_id     BIGINT       NOT NULL,
    closed_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_parcel_intake_closure_slot UNIQUE (company_id, slot_id),
    -- Slots without bookings can be deleted (blocked periods): their closure goes with them.
    CONSTRAINT fk_parcel_intake_closure_slot FOREIGN KEY (company_id, slot_id)
        REFERENCES slot (company_id, id) ON DELETE CASCADE
);
