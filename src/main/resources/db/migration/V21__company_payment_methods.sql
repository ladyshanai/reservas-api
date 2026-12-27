-- Each company chooses how its customers can pay. Without rows a company offers what it did until now: only the online
-- payment, or cash if it may not collect online.

CREATE TABLE company_payment_method (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id        BIGINT      NOT NULL REFERENCES company (id),
    method            VARCHAR(20) NOT NULL,
    enabled           BOOLEAN     NOT NULL,
    instructions      VARCHAR(300),             -- what the customer reads: where to pay, what to send
    transfer_holder   VARCHAR(120),
    transfer_alias    VARCHAR(20),
    transfer_account  VARCHAR(22),              -- CBU or CVU
    updated_by        BIGINT      NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_company_payment_method UNIQUE (company_id, method),
    CONSTRAINT fk_company_payment_method_user FOREIGN KEY (company_id, updated_by) REFERENCES users (company_id, id),
    CONSTRAINT ck_company_payment_method CHECK (method IN ('ONLINE', 'TRANSFER', 'CASH')),
    CONSTRAINT ck_company_payment_method_account CHECK (transfer_account ~ '^[0-9]{22}$'),
    -- Customers cannot transfer without knowing to whom and where.
    CONSTRAINT ck_company_payment_method_transfer CHECK (method <> 'TRANSFER' OR NOT enabled OR
        (transfer_holder IS NOT NULL AND (transfer_alias IS NOT NULL OR transfer_account IS NOT NULL)))
);

-- The server has a single account at the online provider: a new company does not collect online until it has its own.
ALTER TABLE company ADD COLUMN online_payments_allowed BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE company SET online_payments_allowed = TRUE;

-- How its customer chose to pay it. NULL in the ones made before, by the company, or quoted.
ALTER TABLE booking
    ADD COLUMN payment_method VARCHAR(20),
    ADD CONSTRAINT ck_booking_payment_method CHECK (payment_method IN ('ONLINE', 'TRANSFER', 'CASH'));
