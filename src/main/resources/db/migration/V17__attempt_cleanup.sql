-- Attempt limits: counters that go away sooner.
-- counted_until: when the count that started with the first attempt ends. expires_at is
-- the same, or later while blocked; giving back the attempt that blocked returns to it.
ALTER TABLE failed_attempt ADD COLUMN counted_until TIMESTAMPTZ;
UPDATE failed_attempt SET counted_until = expires_at;
ALTER TABLE failed_attempt ALTER COLUMN counted_until SET NOT NULL;

-- The cleanup runs every hour and only reads what already expired.
CREATE INDEX ix_failed_attempt_expires_at ON failed_attempt (expires_at);
