-- =====================================================================
-- V2 - First company: CS viajes y comisiones (Carlos)
-- Configuration data only. No rates (Carlos loads them from the admin
-- panel) and no users (the admin is created at startup from .env).
-- Names shown to end users stay in Spanish.
-- =====================================================================

INSERT INTO company (slug, name, primary_color, secondary_color)
VALUES ('cs-viajes-y-comisiones', 'CS viajes y comisiones', '#0548B0', '#FDE718');

-- Offerings -------------------------------------------------------------
INSERT INTO offering (company_id, code, name, module, pricing_mode)
SELECT c.id, o.code, o.name, 'TRANSFERS', o.pricing_mode
FROM company c
CROSS JOIN (VALUES
    ('DOOR_TO_DOOR', 'Puerta a puerta', 'FIXED'),
    ('PARCEL',       'Paquetería',      'QUOTED'),
    ('EXCLUSIVE',    'Viaje exclusivo', 'QUOTED')
) AS o (code, name, pricing_mode)
WHERE c.slug = 'cs-viajes-y-comisiones';

-- Parcels travel on door-to-door slots.
UPDATE offering parcel
SET base_offering_id = d2d.id
FROM offering d2d, company c
WHERE c.slug = 'cs-viajes-y-comisiones'
  AND parcel.company_id = c.id AND parcel.code = 'PARCEL'
  AND d2d.company_id    = c.id AND d2d.code    = 'DOOR_TO_DOOR';

-- Door to door: Monday, Wednesday and Friday, 4 seats per route.
INSERT INTO offering_schedule (company_id, offering_id, day_of_week, departure_time, route, capacity)
SELECT o.company_id, o.id, d.day, r.departure_time, r.route, 4
FROM offering o
JOIN company c ON c.id = o.company_id
CROSS JOIN (VALUES (1), (3), (5)) AS d (day)
CROSS JOIN (VALUES
    (TIME '03:00', 'Rojas a Capital'),
    (TIME '16:00', 'Capital a Rojas')
) AS r (departure_time, route)
WHERE c.slug = 'cs-viajes-y-comisiones' AND o.code = 'DOOR_TO_DOOR';

-- Exclusive trip: Tuesday, Thursday, Saturday and Sunday, time to be agreed, no seat limit.
INSERT INTO offering_schedule (company_id, offering_id, day_of_week)
SELECT o.company_id, o.id, d.day
FROM offering o
JOIN company c ON c.id = o.company_id
CROSS JOIN (VALUES (2), (4), (6), (7)) AS d (day)
WHERE c.slug = 'cs-viajes-y-comisiones' AND o.code = 'EXCLUSIVE';
