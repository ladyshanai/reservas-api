-- =====================================================================
-- V16 - Who may manage a booking without an account.
-- The booking code only identifies a booking. Managing it needs the
-- private key of a browser that was given access. Neither keys nor access
-- codes are stored, only their hashes.
-- Existing bookings get no access: the company issues them an access code.
-- =====================================================================

-- One row per booking a browser may manage. The same browser (key_hash)
-- may have several, and each one ends on its own.
CREATE TABLE booking_access (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id  BIGINT      NOT NULL REFERENCES company (id),
    booking_id  BIGINT      NOT NULL,
    key_hash    VARCHAR(64) NOT NULL,   -- SHA-256 of a 256-bit random key
    retry_hash  VARCHAR(64),            -- SHA-256 of the secret that proves a repeated booking request
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_booking_access UNIQUE (company_id, booking_id, key_hash),
    CONSTRAINT fk_booking_access_booking FOREIGN KEY (company_id, booking_id) REFERENCES booking (company_id, id)
);
CREATE INDEX ix_booking_access_key ON booking_access (company_id, key_hash);

-- Single-use code that gives access to another browser. At most one per
-- booking: a new one replaces it, and using it deletes it.
CREATE TABLE booking_access_code (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id  BIGINT       NOT NULL REFERENCES company (id),
    booking_id  BIGINT       NOT NULL,
    code_hash   VARCHAR(100) NOT NULL,  -- BCrypt, as passwords
    expires_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_booking_access_code UNIQUE (company_id, booking_id),
    CONSTRAINT fk_booking_access_code_booking FOREIGN KEY (company_id, booking_id)
        REFERENCES booking (company_id, id)
);

-- Audit: what happened with the accesses and codes of a booking, never the
-- credentials. user_id: who did it from the panel; NULL if it was the
-- customer or the passing of time.
CREATE TABLE booking_access_event (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id  BIGINT      NOT NULL REFERENCES company (id),
    booking_id  BIGINT      NOT NULL,
    type        VARCHAR(20) NOT NULL,
    user_id     BIGINT,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_booking_access_event_booking FOREIGN KEY (company_id, booking_id)
        REFERENCES booking (company_id, id),
    CONSTRAINT fk_booking_access_event_user FOREIGN KEY (company_id, user_id) REFERENCES users (company_id, id),
    CONSTRAINT ck_booking_access_event_type CHECK (type IN
        ('ACCESS_GRANTED', 'ACCESS_REVOKED', 'ACCESS_EXPIRED',
         'CODE_ISSUED', 'CODE_USED', 'CODE_REVOKED', 'CODE_EXPIRED'))
);
CREATE INDEX ix_booking_access_event_booking ON booking_access_event (company_id, booking_id);

-- Failed attempts on public pages, so a restart does not forget them.
-- key_hash hides what was counted (company, booking, IP). Expired rows are
-- deleted every night.
CREATE TABLE failed_attempt (
    key_hash    VARCHAR(64) PRIMARY KEY,
    failures    INTEGER     NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_failed_attempt_failures CHECK (failures > 0)
);
