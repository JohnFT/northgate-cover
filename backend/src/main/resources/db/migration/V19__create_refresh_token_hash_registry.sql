-- Global refresh token hash uniqueness.
--
-- Current hashes (authentication_sessions) and consumed hashes
-- (refresh_token_history) live in different tables, so their independent
-- unique constraints cannot prevent the same hash from existing in both, and
-- existence checks across the two tables race under concurrency.
--
-- Every hash is reserved here exactly once, inside the transaction that issues
-- it. The primary key makes the reservation authoritative across concurrent
-- transactions, and the foreign keys guarantee that no current or consumed
-- hash can exist without a reservation. Rows are never updated or deleted, so
-- a hash can never be issued again, and a consumed token can never become a
-- current token again.

CREATE TABLE write_model.refresh_token_hashes (

    token_hash VARCHAR(64) NOT NULL,

    reserved_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_refresh_token_hashes
        PRIMARY KEY (token_hash),

    CONSTRAINT ck_refresh_token_hashes_hash
        CHECK (
            token_hash ~ '^[a-f0-9]{64}$'
        )
);

-- Register hashes issued before this migration.

INSERT INTO write_model.refresh_token_hashes (token_hash, reserved_at)
SELECT refresh_token_hash, COALESCE(last_refreshed_at, created_at)
FROM write_model.authentication_sessions
ON CONFLICT (token_hash) DO NOTHING;

INSERT INTO write_model.refresh_token_hashes (token_hash, reserved_at)
SELECT token_hash, consumed_at
FROM write_model.refresh_token_history
ON CONFLICT (token_hash) DO NOTHING;

ALTER TABLE write_model.authentication_sessions
    ADD CONSTRAINT fk_authentication_sessions_token_hash
        FOREIGN KEY (refresh_token_hash)
        REFERENCES write_model.refresh_token_hashes (token_hash);

ALTER TABLE write_model.refresh_token_history
    ADD CONSTRAINT fk_refresh_token_history_token_hash
        FOREIGN KEY (token_hash)
        REFERENCES write_model.refresh_token_hashes (token_hash);

CREATE FUNCTION write_model.prevent_refresh_token_hash_modification()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    RAISE EXCEPTION
        'Refresh token hash reservations are immutable';

END;
$$;

CREATE TRIGGER trg_prevent_refresh_token_hash_modification
BEFORE UPDATE OR DELETE
ON write_model.refresh_token_hashes
FOR EACH ROW
EXECUTE FUNCTION
    write_model.prevent_refresh_token_hash_modification();

CREATE TRIGGER trg_prevent_refresh_token_hash_truncate
BEFORE TRUNCATE
ON write_model.refresh_token_hashes
FOR EACH STATEMENT
EXECUTE FUNCTION
    write_model.prevent_refresh_token_hash_modification();

-- Session revocation reasons are a controlled vocabulary
-- (SessionRevocationReason).

ALTER TABLE write_model.authentication_sessions
    ADD CONSTRAINT ck_authentication_sessions_revocation_reason
        CHECK (
            revocation_reason IS NULL
            OR revocation_reason IN (
                'USER_LOGOUT',
                'PASSWORD_CHANGED',
                'USER_DEACTIVATED',
                'CREDENTIALS_LOCKED',
                'REFRESH_TOKEN_REUSE',
                'ADMINISTRATIVE_REVOCATION'
            )
        );
