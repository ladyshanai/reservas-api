-- A company turns its services on and off. Closing sits in between: no new bookings, but the ones already made
-- go on until they are finished.
ALTER TABLE offering ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ENABLED';

UPDATE offering SET status = 'DISABLED' WHERE NOT active;

ALTER TABLE offering
    DROP COLUMN active,
    ADD CONSTRAINT ck_offering_status CHECK (status IN ('ENABLED', 'CLOSING', 'DISABLED'));
