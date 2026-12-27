-- Routes become data of each company: schedules, departures, prices and exclusive trips point to them instead of
-- repeating a free text or a direction fixed in the code. Every text already in use becomes a route with that very
-- name, so nothing that customers or the company see changes.

CREATE TABLE route (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id   BIGINT      NOT NULL REFERENCES company (id),
    name         VARCHAR(80) NOT NULL,             -- what customers see, e.g. 'Rojas a Capital'
    origin       VARCHAR(80),                      -- NULL only for routes created by this migration
    destination  VARCHAR(80),
    on_request   BOOLEAN     NOT NULL DEFAULT FALSE,  -- offered in trips with an agreed time (exclusive)
    active       BOOLEAN     NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_route_company_id   UNIQUE (company_id, id),
    CONSTRAINT uq_route_company_name UNIQUE (company_id, name),
    CONSTRAINT ck_route_name CHECK (btrim(name) <> '')
);

-- Names that only old departures use are kept, but not offered.
INSERT INTO route (company_id, name, active)
SELECT company_id, route, bool_or(in_schedule)
FROM (SELECT company_id, route, TRUE AS in_schedule FROM offering_schedule WHERE departure_time IS NOT NULL
      UNION ALL
      SELECT company_id, route, FALSE FROM slot) AS used
WHERE btrim(route) <> ''
GROUP BY company_id, route;

-- 'Rojas a Capital' says where it leaves from and where it goes. Any other text is left for the company to complete.
UPDATE route
SET origin = btrim(split_part(name, ' a ', 1)), destination = btrim(split_part(name, ' a ', 2))
WHERE name ~ '\S a \S' AND split_part(name, ' a ', 3) = '';

-- Schedules ---------------------------------------------------------------
ALTER TABLE offering_schedule
    ADD COLUMN route_id BIGINT,
    ADD CONSTRAINT fk_schedule_route FOREIGN KEY (company_id, route_id) REFERENCES route (company_id, id);

UPDATE offering_schedule s
SET route_id = r.id
FROM route r
WHERE r.company_id = s.company_id AND r.name = s.route AND s.departure_time IS NOT NULL;

ALTER TABLE offering_schedule
    DROP CONSTRAINT uq_schedule,
    ADD CONSTRAINT uq_schedule UNIQUE NULLS NOT DISTINCT
        (company_id, offering_id, day_of_week, departure_time, route_id);

-- Departures: they keep the text too, as the record of what their customers saw ----------------------------
ALTER TABLE slot
    ADD COLUMN route_id BIGINT,
    ADD CONSTRAINT fk_slot_route FOREIGN KEY (company_id, route_id) REFERENCES route (company_id, id);

UPDATE slot s
SET route_id = r.id
FROM route r
WHERE r.company_id = s.company_id AND r.name = s.route;

ALTER TABLE slot
    DROP CONSTRAINT uq_slot,
    ADD CONSTRAINT uq_slot UNIQUE NULLS NOT DISTINCT
        (company_id, offering_id, slot_date, departure_time, route_id);

-- Nothing can be left without its route: if it were, the whole migration is undone.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM offering_schedule
               WHERE departure_time IS NOT NULL AND btrim(route) <> '' AND route_id IS NULL)
        OR EXISTS (SELECT 1 FROM slot WHERE btrim(route) <> '' AND route_id IS NULL) THEN
        RAISE EXCEPTION 'V20: a schedule or a departure was left without its route';
    END IF;
END $$;

ALTER TABLE offering_schedule DROP COLUMN route;

-- Departures without seats: the ones of a parcel service that does not travel with passengers.
ALTER TABLE slot
    ALTER COLUMN capacity DROP NOT NULL,
    DROP CONSTRAINT ck_slot_seats,
    ADD CONSTRAINT ck_slot_seats CHECK (CASE WHEN capacity IS NULL THEN booked_seats = 0
                                             ELSE capacity >= 0 AND booked_seats BETWEEN 0 AND capacity END);

-- Prices: NULL = every route without a price of its own -----------------------------------------------------
ALTER TABLE rate
    ADD COLUMN route_id BIGINT,
    ADD CONSTRAINT fk_rate_route FOREIGN KEY (company_id, route_id) REFERENCES route (company_id, id),
    DROP CONSTRAINT uq_rate,
    ADD CONSTRAINT uq_rate UNIQUE NULLS NOT DISTINCT (company_id, offering_id, variant, route_id, valid_from);

-- Exclusive trips: the two directions fixed in the code become routes of the companies with that service ----
INSERT INTO route (company_id, name, on_request)
SELECT o.company_id, d.name, TRUE
FROM offering o
CROSS JOIN (VALUES ('Ida a Capital'), ('Búsqueda en Capital')) AS d (name)
WHERE o.code = 'EXCLUSIVE'
ON CONFLICT (company_id, name) DO UPDATE SET on_request = TRUE, active = TRUE;

ALTER TABLE exclusive_trip
    ADD COLUMN route_id   BIGINT,
    ADD COLUMN route_name VARCHAR(80),
    ADD CONSTRAINT fk_exclusive_trip_route FOREIGN KEY (company_id, route_id) REFERENCES route (company_id, id);

UPDATE exclusive_trip t
SET route_id = r.id, route_name = r.name
FROM route r
WHERE r.company_id = t.company_id
  AND r.name = CASE t.direction WHEN 'OUTBOUND' THEN 'Ida a Capital' ELSE 'Búsqueda en Capital' END;

ALTER TABLE exclusive_trip DROP COLUMN direction;
