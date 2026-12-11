-- =====================================================================
-- V1 - Multi-tenant core
-- Every business table carries company_id. Foreign keys between business
-- tables include company_id, so the database itself prevents a row of one
-- company from pointing to data of another.
-- Business rules (days, times, capacity, prices) are data, not code.
-- =====================================================================

-- ---------------------------------------------------------------------
-- company
-- ---------------------------------------------------------------------
CREATE TABLE company (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug             VARCHAR(60)  NOT NULL,
    name             VARCHAR(120) NOT NULL,
    logo_url         VARCHAR(500),
    primary_color    VARCHAR(7),
    secondary_color  VARCHAR(7),
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_company_slug UNIQUE (slug),
    CONSTRAINT ck_company_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_company_primary_color   CHECK (primary_color   IS NULL OR primary_color   ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT ck_company_secondary_color CHECK (secondary_color IS NULL OR secondary_color ~ '^#[0-9A-Fa-f]{6}$')
);

-- ---------------------------------------------------------------------
-- users ("user" is a reserved word in PostgreSQL)
-- ---------------------------------------------------------------------
CREATE TABLE users (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id     BIGINT       NOT NULL REFERENCES company (id),
    name           VARCHAR(120) NOT NULL,
    phone          VARCHAR(30)  NOT NULL,
    email          VARCHAR(254),
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_company_id    UNIQUE (company_id, id),
    CONSTRAINT uq_users_company_phone UNIQUE (company_id, phone),
    CONSTRAINT ck_users_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
);
-- Email is optional, but unique within the company when present.
CREATE UNIQUE INDEX uq_users_company_email
    ON users (company_id, lower(email)) WHERE email IS NOT NULL;

-- ---------------------------------------------------------------------
-- offering: a service offered by a company (door to door, parcel, ...)
-- ---------------------------------------------------------------------
CREATE TABLE offering (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id        BIGINT       NOT NULL REFERENCES company (id),
    code              VARCHAR(40)  NOT NULL,
    name              VARCHAR(100) NOT NULL,
    module            VARCHAR(30)  NOT NULL,
    pricing_mode      VARCHAR(20)  NOT NULL,
    -- Offering whose slots this one shares (parcels travel on door-to-door slots).
    base_offering_id  BIGINT,
    active            BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_offering_company_id   UNIQUE (company_id, id),
    CONSTRAINT uq_offering_company_code UNIQUE (company_id, code),
    CONSTRAINT ck_offering_module       CHECK (module IN ('TRANSFERS')),
    CONSTRAINT ck_offering_pricing_mode CHECK (pricing_mode IN ('FIXED', 'QUOTED')),
    CONSTRAINT ck_offering_code         CHECK (code ~ '^[A-Z0-9_]+$'),
    CONSTRAINT fk_offering_base FOREIGN KEY (company_id, base_offering_id)
        REFERENCES offering (company_id, id)
);

-- ---------------------------------------------------------------------
-- offering_schedule: weekly rule of an offering, stored as data.
-- departure_time NULL = enabled day, time to be agreed (e.g. exclusive trip).
-- capacity NULL       = no seat limit.
-- ---------------------------------------------------------------------
CREATE TABLE offering_schedule (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id      BIGINT      NOT NULL REFERENCES company (id),
    offering_id     BIGINT      NOT NULL,
    day_of_week     SMALLINT    NOT NULL,          -- 1 = Monday ... 7 = Sunday (ISO)
    departure_time  TIME,
    route           VARCHAR(80),                   -- e.g. 'Rojas a Capital'
    capacity        INTEGER,
    active          BOOLEAN     NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_schedule_offering FOREIGN KEY (company_id, offering_id)
        REFERENCES offering (company_id, id),
    CONSTRAINT ck_schedule_day      CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_schedule_capacity CHECK (capacity IS NULL OR capacity > 0),
    CONSTRAINT uq_schedule UNIQUE NULLS NOT DISTINCT
        (company_id, offering_id, day_of_week, departure_time, route)
);

-- ---------------------------------------------------------------------
-- slot: a concrete departure or time slot, generated from offering_schedule.
-- CHECK on booked_seats: the database rejects overbooking even if code fails.
-- ---------------------------------------------------------------------
CREATE TABLE slot (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id      BIGINT      NOT NULL REFERENCES company (id),
    offering_id     BIGINT      NOT NULL,
    slot_date       DATE        NOT NULL,
    departure_time  TIME        NOT NULL,
    route           VARCHAR(80),
    capacity        INTEGER     NOT NULL,
    booked_seats    INTEGER     NOT NULL DEFAULT 0,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_slot_company_id UNIQUE (company_id, id),
    CONSTRAINT fk_slot_offering FOREIGN KEY (company_id, offering_id)
        REFERENCES offering (company_id, id),
    CONSTRAINT ck_slot_seats  CHECK (capacity >= 0 AND booked_seats BETWEEN 0 AND capacity),
    CONSTRAINT ck_slot_status CHECK (status IN ('ACTIVE', 'CANCELLED')),
    CONSTRAINT uq_slot UNIQUE NULLS NOT DISTINCT
        (company_id, offering_id, slot_date, departure_time, route)
);
CREATE INDEX ix_slot_company_date ON slot (company_id, slot_date);

-- ---------------------------------------------------------------------
-- booking: common part of every booking. Module-specific data lives in
-- the module tables (passenger transfer, parcel, exclusive trip).
-- ---------------------------------------------------------------------
CREATE TABLE booking (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id     BIGINT        NOT NULL REFERENCES company (id),
    user_id        BIGINT        NOT NULL,
    offering_id    BIGINT        NOT NULL,
    slot_id        BIGINT,                  -- NULL for on-request offerings (exclusive trip)
    booking_date   DATE          NOT NULL,  -- slot date or requested date
    seats          INTEGER       NOT NULL DEFAULT 1,
    status         VARCHAR(20)   NOT NULL,
    applied_price  NUMERIC(12,2),           -- price in force when booked, or quoted price
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_booking_company_id UNIQUE (company_id, id),
    CONSTRAINT fk_booking_user FOREIGN KEY (company_id, user_id)
        REFERENCES users (company_id, id),
    CONSTRAINT fk_booking_offering FOREIGN KEY (company_id, offering_id)
        REFERENCES offering (company_id, id),
    CONSTRAINT fk_booking_slot FOREIGN KEY (company_id, slot_id)
        REFERENCES slot (company_id, id),
    CONSTRAINT ck_booking_seats CHECK (seats >= 0),
    CONSTRAINT ck_booking_price CHECK (applied_price IS NULL OR applied_price >= 0),
    CONSTRAINT ck_booking_status CHECK (status IN
        ('REQUESTED', 'QUOTED', 'CONFIRMED', 'REJECTED', 'CANCELLED', 'COMPLETED'))
);
CREATE INDEX ix_booking_company_user ON booking (company_id, user_id);
CREATE INDEX ix_booking_company_date ON booking (company_id, booking_date);
CREATE INDEX ix_booking_slot         ON booking (company_id, slot_id);

-- ---------------------------------------------------------------------
-- rate: price history of an offering, by valid-from date.
-- ---------------------------------------------------------------------
CREATE TABLE rate (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id   BIGINT        NOT NULL REFERENCES company (id),
    offering_id  BIGINT        NOT NULL,
    amount       NUMERIC(12,2) NOT NULL,
    currency     CHAR(3)       NOT NULL DEFAULT 'ARS',
    valid_from   DATE          NOT NULL,
    CONSTRAINT fk_rate_offering FOREIGN KEY (company_id, offering_id)
        REFERENCES offering (company_id, id),
    CONSTRAINT ck_rate_amount CHECK (amount >= 0),
    CONSTRAINT uq_rate UNIQUE (company_id, offering_id, valid_from)
);

-- ---------------------------------------------------------------------
-- blocked_period: single day (start = end) or range.
-- offering_id NULL = blocks every offering of the company.
-- ---------------------------------------------------------------------
CREATE TABLE blocked_period (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id   BIGINT       NOT NULL REFERENCES company (id),
    offering_id  BIGINT,
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    reason       VARCHAR(200) NOT NULL,
    CONSTRAINT fk_blocked_offering FOREIGN KEY (company_id, offering_id)
        REFERENCES offering (company_id, id),
    CONSTRAINT ck_blocked_range CHECK (end_date >= start_date)
);
CREATE INDEX ix_blocked_company_dates ON blocked_period (company_id, start_date, end_date);
