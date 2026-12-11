-- =====================================================================
-- V6 - Each slot remembers the weekly rule it came from, so editing a rule
--      (time, route, capacity) can update its future slots.
-- =====================================================================
ALTER TABLE offering_schedule ADD CONSTRAINT uq_schedule_company_id UNIQUE (company_id, id);

ALTER TABLE slot ADD COLUMN schedule_id BIGINT;
ALTER TABLE slot ADD CONSTRAINT fk_slot_schedule FOREIGN KEY (company_id, schedule_id)
    REFERENCES offering_schedule (company_id, id);

-- Links the slots generated before this migration to their rule.
UPDATE slot s
SET schedule_id = r.id
FROM offering_schedule r
WHERE r.company_id = s.company_id
  AND r.offering_id = s.offering_id
  AND r.day_of_week = EXTRACT(ISODOW FROM s.slot_date)
  AND r.departure_time = s.departure_time
  AND r.route IS NOT DISTINCT FROM s.route;

CREATE INDEX ix_slot_schedule ON slot (company_id, schedule_id, slot_date);
