-- ---------------------------------------------------------------------
-- Rates by service (step D1).
-- * A rate can be for one option of the offering ("variant"): parcels are priced by size
--   (SMALL, MEDIUM, LARGE); door to door and exclusive trips have a single STANDARD price.
-- * The exclusive trip stops being quoted: its price is the rate in force on the trip date.
--   Parcels are still quoted by the company; their rates are the base price per size.
-- ---------------------------------------------------------------------
ALTER TABLE rate ADD COLUMN variant VARCHAR(20) NOT NULL DEFAULT 'STANDARD';
ALTER TABLE rate ADD CONSTRAINT ck_rate_variant CHECK (variant ~ '^[A-Z_]{1,20}$');

ALTER TABLE rate DROP CONSTRAINT uq_rate;
ALTER TABLE rate ADD CONSTRAINT uq_rate UNIQUE (company_id, offering_id, variant, valid_from);

UPDATE offering SET pricing_mode = 'FIXED' WHERE code = 'EXCLUSIVE';
