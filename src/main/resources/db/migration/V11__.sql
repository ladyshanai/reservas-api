ALTER TABLE booking
DROP
CONSTRAINT booking_company_id_fkey;

ALTER TABLE booking
DROP
CONSTRAINT fk_booking_offering;

ALTER TABLE booking
DROP
CONSTRAINT fk_booking_slot;

ALTER TABLE booking
    ADD payment_due_at TIMESTAMP(6) WITH TIME ZONE;

ALTER TABLE booking
    ADD CONSTRAINT FK_BOOKING_ON_OFFERING FOREIGN KEY (offering_id) REFERENCES offering (id);

ALTER TABLE booking
    ADD CONSTRAINT FK_BOOKING_ON_SLOT FOREIGN KEY (slot_id) REFERENCES slot (id);