-- HTTP idempotency records (Phase 6.20, ADR 0002).
--
-- One row per (authenticated actor, operation, Idempotency-Key). A row is
-- inserted as a claim inside the business transaction, before the business
-- command runs, and completed with the original successful response in the
-- same transaction. Business changes, audit records, Outbox messages and the
-- record therefore commit or roll back together. Other transactions never
-- observe a claim that is not completed: an uncommitted row is invisible, and
-- the deferred trigger below rejects any commit that would leave one behind.
--
-- No foreign key to users: Platform must not depend on Identity or User
-- persistence. No request payload, token, cookie, password or Authorization
-- header is stored; only a SHA-256 request fingerprint and the response that
-- was returned to the same actor.

CREATE TABLE write_model.idempotency_records (

    record_id UUID NOT NULL,

    actor_id UUID NOT NULL,

    operation VARCHAR(50) NOT NULL,

    idempotency_key UUID NOT NULL,

    request_fingerprint VARCHAR(64) NOT NULL,

    fingerprint_version SMALLINT NOT NULL,

    response_status SMALLINT,

    response_content_type VARCHAR(100),

    response_headers JSONB,

    response_body TEXT,

    created_at TIMESTAMPTZ NOT NULL,

    completed_at TIMESTAMPTZ,

    expires_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_idempotency_records
        PRIMARY KEY (record_id),

    -- Authoritative scope uniqueness under concurrency.
    CONSTRAINT uq_idempotency_records_scope
        UNIQUE (actor_id, operation, idempotency_key),

    -- Persisted operation identifiers (IdempotencyOperation codes). They
    -- must stay stable across deployments.
    CONSTRAINT ck_idempotency_records_operation
        CHECK (
            operation IN (
                'CREATE_QUOTE',
                'APPROVE_QUOTE',
                'REJECT_QUOTE',
                'ISSUE_POLICY',
                'ENDORSE_POLICY',
                'CANCEL_POLICY',
                'WITHDRAW_CANCELLATION'
            )
        ),

    -- UUID version 4 with the RFC 4122 / RFC 9562 variant.
    CONSTRAINT ck_idempotency_records_key_version
        CHECK (
            substring(idempotency_key::text FROM 15 FOR 1) = '4'
            AND substring(idempotency_key::text FROM 20 FOR 1) IN ('8', '9', 'a', 'b')
        ),

    CONSTRAINT ck_idempotency_records_fingerprint
        CHECK (request_fingerprint ~ '^[a-f0-9]{64}$'),

    CONSTRAINT ck_idempotency_records_fingerprint_version
        CHECK (fingerprint_version >= 1),

    -- Only successful responses are ever stored.
    CONSTRAINT ck_idempotency_records_response_status
        CHECK (response_status IS NULL OR response_status BETWEEN 200 AND 299),

    CONSTRAINT ck_idempotency_records_response_headers
        CHECK (response_headers IS NULL OR jsonb_typeof(response_headers) = 'object'),

    CONSTRAINT ck_idempotency_records_expiration
        CHECK (expires_at > created_at),

    -- A claim carries no response; a completed record carries status,
    -- headers and completion time (content type and body only when the
    -- response had a body).
    CONSTRAINT ck_idempotency_records_completion
        CHECK (
            (
                response_status IS NULL
                AND response_headers IS NULL
                AND response_content_type IS NULL
                AND response_body IS NULL
                AND completed_at IS NULL
            )
            OR
            (
                response_status IS NOT NULL
                AND response_headers IS NOT NULL
                AND completed_at IS NOT NULL
                AND completed_at >= created_at
                AND (response_body IS NULL) = (response_content_type IS NULL)
            )
        )
);

-- Bounded, indexed retention cleanup.
CREATE INDEX idx_idempotency_records_expires_at
    ON write_model.idempotency_records (expires_at);

-- Completed records are immutable; a claim may only be completed by its own
-- transaction, without changing its scope, fingerprint or lifetime. Expired
-- records are removed with DELETE, never overwritten.

CREATE FUNCTION write_model.protect_idempotency_record()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF OLD.response_status IS NOT NULL THEN
        RAISE EXCEPTION
            'Completed idempotency records are immutable';
    END IF;

    IF ROW(
        NEW.record_id,
        NEW.actor_id,
        NEW.operation,
        NEW.idempotency_key,
        NEW.request_fingerprint,
        NEW.fingerprint_version,
        NEW.created_at,
        NEW.expires_at
    ) IS DISTINCT FROM ROW(
        OLD.record_id,
        OLD.actor_id,
        OLD.operation,
        OLD.idempotency_key,
        OLD.request_fingerprint,
        OLD.fingerprint_version,
        OLD.created_at,
        OLD.expires_at
    ) THEN
        RAISE EXCEPTION
            'Idempotency record scope, fingerprint and lifetime cannot be modified';
    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_protect_idempotency_record
BEFORE UPDATE
ON write_model.idempotency_records
FOR EACH ROW
EXECUTE FUNCTION write_model.protect_idempotency_record();

-- A claim must be completed before its transaction commits, so no
-- in-progress record can ever become visible or outlive its transaction.

CREATE FUNCTION write_model.require_completed_idempotency_record()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF EXISTS (
        SELECT 1
        FROM write_model.idempotency_records
        WHERE record_id = NEW.record_id
          AND response_status IS NULL
    ) THEN
        RAISE EXCEPTION
            'Idempotency records must be completed before commit';
    END IF;

    RETURN NULL;

END;
$$;

CREATE CONSTRAINT TRIGGER trg_require_completed_idempotency_record
AFTER INSERT
ON write_model.idempotency_records
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION write_model.require_completed_idempotency_record();
