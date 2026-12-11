-- =====================================================================
-- V5 - Transfers module: exclusive trips (time agreed with the company).
-- =====================================================================

-- Passenger limit of an exclusive trip, as data: the car takes 4 passengers.
UPDATE offering_schedule s
SET capacity = 4
FROM offering o
WHERE s.offering_id = o.id
  AND o.code = 'EXCLUSIVE'
  AND s.departure_time IS NULL
  AND s.capacity IS NULL;

CREATE TABLE exclusive_trip (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id           BIGINT        NOT NULL REFERENCES company (id),
    booking_id           BIGINT        NOT NULL,
    direction            VARCHAR(10)   NOT NULL,   -- OUTBOUND (ida) or RETURN (búsqueda)
    requested_time       TIME          NOT NULL,
    agreed_time          TIME,                     -- set by the company when quoting
    origin_address       VARCHAR(200)  NOT NULL,
    destination_address  VARCHAR(200)  NOT NULL,
    passengers           INTEGER       NOT NULL,
    flight_code          VARCHAR(8),
    -- Filled only while the trip is confirmed: the unique constraint makes it impossible
    -- to have two confirmed exclusive trips on the same day, even under concurrent requests.
    confirmed_date       DATE,
    CONSTRAINT uq_exclusive_trip_booking UNIQUE (company_id, booking_id),
    CONSTRAINT uq_exclusive_trip_confirmed_date UNIQUE (company_id, confirmed_date),
    CONSTRAINT fk_exclusive_trip_booking FOREIGN KEY (company_id, booking_id)
        REFERENCES booking (company_id, id),
    CONSTRAINT ck_exclusive_trip_direction CHECK (direction IN ('OUTBOUND', 'RETURN')),
    CONSTRAINT ck_exclusive_trip_passengers CHECK (passengers > 0)
);
