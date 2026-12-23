-- =====================================================================
-- V15 - Real online payments (Mercado Pago).
-- checkout_url: page of the open checkout, so paying again reuses it
-- instead of leaving two checkouts that could both be paid.
-- TO_REFUND: paid when the booking could no longer be confirmed.
-- DISPUTED: the customer disowned the charge at their bank.
-- refunded_at / refunded_by: refunds made from the panel.
-- Existing payments keep their status.
-- =====================================================================

ALTER TABLE payment
    ADD COLUMN version      BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN checkout_url VARCHAR(500),
    ADD COLUMN refunded_at  TIMESTAMPTZ,
    ADD COLUMN refunded_by  BIGINT,
    ADD CONSTRAINT fk_payment_refunded_by FOREIGN KEY (company_id, refunded_by) REFERENCES users (company_id, id);

ALTER TABLE payment DROP CONSTRAINT ck_payment_status;
ALTER TABLE payment ADD CONSTRAINT ck_payment_status
    CHECK (status IN ('PENDING', 'APPROVED', 'EXPIRED', 'TO_REFUND', 'REFUNDED', 'DISPUTED'));

-- Each notice of the provider names a payment by its id there.
CREATE INDEX ix_payment_external_id ON payment (company_id, external_id);
