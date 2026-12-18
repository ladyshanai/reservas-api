-- =====================================================================
-- V8: customers book without an account.
-- The booking keeps the customer's contact data and a code to look it up.
-- Only administrators keep a user account.
-- =====================================================================

ALTER TABLE booking
    ADD COLUMN code           VARCHAR(8),
    ADD COLUMN customer_name  VARCHAR(120),
    ADD COLUMN customer_phone VARCHAR(15),
    ADD COLUMN customer_email VARCHAR(254);

-- Existing bookings take the data of the account that made them and get a code.
-- Same alphabet as BookingCode (no 0/O, 1/I/L). The id inside generate_series makes it run once per row.
UPDATE booking b
SET customer_name  = u.name,
    customer_phone = u.phone,
    customer_email = u.email,
    code = (SELECT string_agg(substr('23456789ABCDEFGHJKMNPQRSTUVWXYZ', 1 + floor(random() * 31)::int, 1), '')
            FROM generate_series(1, 8 + 0 * b.id))
FROM users u
WHERE u.company_id = b.company_id
  AND u.id = b.user_id;

ALTER TABLE booking
    ALTER COLUMN code SET NOT NULL,
    ALTER COLUMN customer_name SET NOT NULL,
    ALTER COLUMN customer_phone SET NOT NULL,
    ADD CONSTRAINT uq_booking_company_code UNIQUE (company_id, code),
    ADD CONSTRAINT ck_booking_code CHECK (code ~ '^[2-9A-HJKMNP-Z]{8}$'),
    DROP CONSTRAINT fk_booking_user,
    DROP COLUMN user_id;

-- Daily limit per phone: bookings of a phone created since the start of the day.
CREATE INDEX ix_booking_company_phone_created ON booking (company_id, customer_phone, created_at);

-- Customer accounts are no longer used.
DELETE FROM users WHERE role = 'CUSTOMER';
ALTER TABLE users
    DROP CONSTRAINT ck_users_role,
    ADD CONSTRAINT ck_users_role CHECK (role = 'ADMIN');
