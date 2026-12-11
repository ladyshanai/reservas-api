-- =====================================================================
-- V4 - Transfers module: parcels (quoted by the company) and their photos.
-- =====================================================================

-- Parcels add one stage to the booking life cycle: picked up (PICKED_UP).
-- COMPLETED means delivered.
ALTER TABLE booking DROP CONSTRAINT ck_booking_status;
ALTER TABLE booking ADD CONSTRAINT ck_booking_status CHECK (status IN
    ('REQUESTED', 'QUOTED', 'CONFIRMED', 'PICKED_UP', 'REJECTED', 'CANCELLED', 'COMPLETED'));

CREATE TABLE parcel (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id           BIGINT        NOT NULL REFERENCES company (id),
    booking_id           BIGINT        NOT NULL,
    type                 VARCHAR(10)   NOT NULL,   -- SHIPMENT (envío) or PICKUP (retiro)
    origin_address       VARCHAR(200)  NOT NULL,
    destination_address  VARCHAR(200)  NOT NULL,
    description          VARCHAR(500)  NOT NULL,
    size                 VARCHAR(10)   NOT NULL,
    cash_envelope        BOOLEAN       NOT NULL DEFAULT FALSE,
    declared_amount      NUMERIC(12,2),
    sender_name          VARCHAR(100)  NOT NULL,
    sender_phone         VARCHAR(15)   NOT NULL,
    recipient_name       VARCHAR(100)  NOT NULL,
    recipient_phone      VARCHAR(15)   NOT NULL,
    CONSTRAINT uq_parcel_company_id UNIQUE (company_id, id),
    CONSTRAINT uq_parcel_booking    UNIQUE (company_id, booking_id),
    CONSTRAINT fk_parcel_booking FOREIGN KEY (company_id, booking_id)
        REFERENCES booking (company_id, id),
    CONSTRAINT ck_parcel_type CHECK (type IN ('SHIPMENT', 'PICKUP')),
    CONSTRAINT ck_parcel_size CHECK (size IN ('SMALL', 'MEDIUM', 'LARGE')),
    -- A cash envelope always declares a positive amount; any other parcel declares none.
    CONSTRAINT ck_parcel_declared_amount CHECK (
        (cash_envelope AND declared_amount > 0) OR (NOT cash_envelope AND declared_amount IS NULL))
);

-- Only a random storage key is saved: never a path or file name sent by the client.
CREATE TABLE parcel_photo (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id    BIGINT       NOT NULL REFERENCES company (id),
    parcel_id     BIGINT       NOT NULL,
    storage_key   VARCHAR(64)  NOT NULL UNIQUE,
    content_type  VARCHAR(20)  NOT NULL,
    size_bytes    INTEGER      NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_parcel_photo_parcel FOREIGN KEY (company_id, parcel_id)
        REFERENCES parcel (company_id, id),
    CONSTRAINT ck_parcel_photo_type CHECK (content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT ck_parcel_photo_size CHECK (size_bytes > 0)
);
CREATE INDEX ix_parcel_photo_parcel ON parcel_photo (company_id, parcel_id);
