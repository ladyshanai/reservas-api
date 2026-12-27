-- Each company collects online in its own account at the payment provider, which it connects from the panel.
-- The permissions to use it are stored encrypted, with a key that is not in the database.

CREATE TABLE payment_account (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id          BIGINT      NOT NULL REFERENCES company (id),
    external_id         VARCHAR(40) NOT NULL,   -- the account at the provider
    holder              VARCHAR(160),           -- how its owner recognizes it; NULL if the provider did not tell
    live                BOOLEAN     NOT NULL,   -- FALSE: a test account, no real money
    status              VARCHAR(20) NOT NULL,
    access_token        TEXT,                   -- both encrypted
    refresh_token       TEXT,
    expires_at          TIMESTAMPTZ NOT NULL,
    renewing_until      TIMESTAMPTZ,            -- someone is renewing them: each refresh token works only once
    connected_by        BIGINT      NOT NULL,
    connected_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_payment_account_company UNIQUE (company_id),
    CONSTRAINT fk_payment_account_user FOREIGN KEY (company_id, connected_by) REFERENCES users (company_id, id),
    CONSTRAINT ck_payment_account_status CHECK (status IN ('CONNECTED', 'RECONNECT', 'CLOSING', 'DISCONNECTED')),
    CONSTRAINT ck_payment_account_tokens CHECK ((access_token IS NOT NULL AND refresh_token IS NOT NULL)
        = (status IN ('CONNECTED', 'CLOSING')))
);
-- The money of an account belongs to one company.
CREATE UNIQUE INDEX uq_payment_account_external ON payment_account (external_id) WHERE status <> 'DISCONNECTED';

ALTER TABLE payment
    -- The account that collects it. NULL if it was not online, or from before each company had its own.
    ADD COLUMN account_id VARCHAR(40),
    -- Its booking was closed without knowing whether it was paid, because the account was not reachable.
    ADD COLUMN outcome_unknown BOOLEAN NOT NULL DEFAULT FALSE;

-- A notice of the provider only brings the id of the order: it tells which company it is about.
DROP INDEX ix_payment_external_id;
CREATE INDEX ix_payment_external_id ON payment (external_id);
CREATE INDEX ix_payment_outcome_unknown ON payment (company_id) WHERE outcome_unknown;
