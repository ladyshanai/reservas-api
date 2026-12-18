-- =====================================================================
-- V10 - Online payments. Fixed-price bookings (door to door, exclusive)
-- wait for their payment holding their seats or day until payment_due_at;
-- unpaid in time, they expire and the place is given back.
-- =====================================================================

ALTER TABLE booking DROP CONSTRAINT ck_booking_status;
ALTER TABLE booking ADD CONSTRAINT ck_booking_status CHECK (status IN
    ('REQUESTED', 'QUOTED', 'PENDING_PAYMENT', 'CONFIRMED', 'PICKED_UP', 'REJECTED', 'CANCELLED', 'EXPIRED',
     'COMPLETED'));

ALTER TABLE booking ADD COLUMN payment_due_at TIMESTAMPTZ;
ALTER TABLE booking ADD CONSTRAINT ck_booking_payment_due
    CHECK (status <> 'PENDING_PAYMENT' OR payment_due_at IS NOT NULL);
-- The expiry job looks for unpaid bookings whose time ran out.
CREATE INDEX ix_booking_payment_due ON booking (company_id, status, payment_due_at);

-- One payment per booking: retrying the checkout reuses the row.
CREATE TABLE payment (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id   BIGINT         NOT NULL REFERENCES company (id),
    booking_id   BIGINT         NOT NULL,
    provider     VARCHAR(20)    NOT NULL,   -- SIMULATED for now, MERCADO_PAGO later
    external_id  VARCHAR(100)   NOT NULL,   -- id of the payment at the provider
    status       VARCHAR(20)    NOT NULL,
    amount       NUMERIC(12, 2) NOT NULL,
    currency     VARCHAR(3)     NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_payment_booking UNIQUE (company_id, booking_id),
    CONSTRAINT fk_payment_booking FOREIGN KEY (company_id, booking_id) REFERENCES booking (company_id, id),
    CONSTRAINT ck_payment_status CHECK (status IN ('PENDING', 'APPROVED', 'EXPIRED')),
    CONSTRAINT ck_payment_amount CHECK (amount >= 0)
);
