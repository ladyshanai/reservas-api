-- Each company sets its own booking rules and uploads its logo. Every value starts as the one that was fixed in the
-- configuration of the app, so nothing changes until a company changes it.

CREATE TABLE company_settings (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id                 BIGINT  NOT NULL REFERENCES company (id),
    daily_booking_limit        INTEGER NOT NULL,
    payment_minutes            INTEGER NOT NULL,
    manual_payment_hours       INTEGER NOT NULL,
    cancellation_notice_hours  INTEGER NOT NULL,
    CONSTRAINT uq_company_settings_company UNIQUE (company_id),
    CONSTRAINT ck_company_settings_daily_limit    CHECK (daily_booking_limit BETWEEN 1 AND 20),
    CONSTRAINT ck_company_settings_payment        CHECK (payment_minutes BETWEEN 15 AND 120),
    CONSTRAINT ck_company_settings_manual_payment CHECK (manual_payment_hours BETWEEN 1 AND 72),
    CONSTRAINT ck_company_settings_cancellation   CHECK (cancellation_notice_hours BETWEEN 0 AND 72)
);

INSERT INTO company_settings (company_id, daily_booking_limit, payment_minutes, manual_payment_hours,
                              cancellation_notice_hours)
SELECT id, 4, 30, 24, 0 FROM company;

-- Rules of one service. The ones that travel on the departures of another use those of that one.
ALTER TABLE offering
    ADD COLUMN booking_window_days INTEGER NOT NULL DEFAULT 60,
    ADD COLUMN min_notice_hours    INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN max_seats           INTEGER NOT NULL DEFAULT 10,
    ADD CONSTRAINT ck_offering_booking_window CHECK (booking_window_days BETWEEN 1 AND 90),
    ADD CONSTRAINT ck_offering_min_notice     CHECK (min_notice_hours BETWEEN 0 AND 72),
    ADD CONSTRAINT ck_offering_max_seats      CHECK (max_seats BETWEEN 1 AND 10);

UPDATE offering SET booking_window_days = 90 WHERE code = 'EXCLUSIVE';

-- The notice each booking was made with: changing the rule never changes it.
ALTER TABLE booking
    ADD COLUMN cancellation_notice_hours INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_booking_cancellation_notice CHECK (cancellation_notice_hours BETWEEN 0 AND 72);

-- The logo is now a file the company uploads. No company had the address of one.
ALTER TABLE company
    DROP COLUMN logo_url,
    ADD COLUMN logo_key VARCHAR(60);
