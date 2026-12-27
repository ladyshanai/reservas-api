-- The staff of a company: administrators and operators. A person joins, or recovers a forgotten password, with a
-- single-use link where they choose it. Existing accounts stay as they are.

ALTER TABLE users
    DROP CONSTRAINT ck_users_role,
    ADD CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'OPERATOR')),
    -- FALSE while an invited person has not chosen their password: they cannot log in yet.
    ADD COLUMN password_set BOOLEAN NOT NULL DEFAULT TRUE;

-- At most one per account: a new one replaces it.
CREATE TABLE account_link (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id  BIGINT      NOT NULL REFERENCES company (id),
    user_id     BIGINT      NOT NULL,
    key_hash    VARCHAR(64) NOT NULL,   -- SHA-256 of a 256-bit random key; the key itself is not stored
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_by  BIGINT,                 -- NULL: whoever runs the platform
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_account_link_user UNIQUE (company_id, user_id),
    CONSTRAINT uq_account_link_key  UNIQUE (company_id, key_hash),
    CONSTRAINT fk_account_link_user FOREIGN KEY (company_id, user_id) REFERENCES users (company_id, id),
    CONSTRAINT fk_account_link_created_by FOREIGN KEY (company_id, created_by) REFERENCES users (company_id, id)
);
