-- =====================================================================
-- V14 - Identifier the website gives to each booking request, so a retry
-- after a lost connection finds the booking already made instead of
-- making another one. NULL for bookings made without it (older ones).
-- =====================================================================

ALTER TABLE booking
    ADD COLUMN request_id UUID,
    ADD CONSTRAINT uq_booking_request UNIQUE (company_id, request_id);
