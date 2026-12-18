-- CQRS read model and projection infrastructure (Phase 6.22, ADR 0003).
--
-- Everything lives in the read_model schema created by V1. The read model is
-- derived exclusively from integration events:
--
--   * No foreign key references write_model. Foreign keys exist only between
--     read model tables.
--   * Every table can be emptied with one TRUNCATE statement and rebuilt by
--     replaying the event history (see ADR 0003, "Projection rebuild").
--   * Business statuses that depend on the calendar (quote expiration,
--     policy PENDING/ACTIVE/CANCELLATION_SCHEDULED/CANCELLED/EXPIRED) are
--     never stored. Only the dated facts are stored and the status is
--     evaluated when the read model is queried, so no scheduled job is
--     needed to keep statuses current.
--
-- Monetary values follow the write model convention: NUMERIC(19, 2) plus an
-- ISO 4217 CHAR(3) currency. Business dates are DATE, technical instants are
-- TIMESTAMPTZ.

-- ---------------------------------------------------------------------------
-- Quote summary: one row per quote.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.quote_summary (

    quote_id UUID NOT NULL,

    business_name VARCHAR(255) NOT NULL,

    business_type VARCHAR(30) NOT NULL,

    insured_value NUMERIC(19, 2) NOT NULL,

    annual_premium NUMERIC(19, 2) NOT NULL,

    currency CHAR(3) NOT NULL,

    start_date DATE NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,

    expires_at TIMESTAMPTZ NOT NULL,

    -- Stored lifecycle only: OPEN or ISSUED. EXPIRED is derived from
    -- expires_at at query time, exactly like Quote.getStatus(now).
    lifecycle_status VARCHAR(20) NOT NULL,

    review_status VARCHAR(20) NOT NULL,

    reviewed_at TIMESTAMPTZ,

    market_id VARCHAR(100) NOT NULL,

    market_version INTEGER NOT NULL,

    policy_id UUID,

    issued_at TIMESTAMPTZ,

    aggregate_version BIGINT NOT NULL,

    last_event_id UUID NOT NULL,

    projected_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_quote_summary
        PRIMARY KEY (quote_id),

    CONSTRAINT ck_quote_summary_business_name
        CHECK (BTRIM(business_name) <> ''),

    CONSTRAINT ck_quote_summary_business_type
        CHECK (BTRIM(business_type) <> ''),

    CONSTRAINT ck_quote_summary_insured_value
        CHECK (insured_value > 0),

    CONSTRAINT ck_quote_summary_annual_premium
        CHECK (annual_premium > 0),

    CONSTRAINT ck_quote_summary_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT ck_quote_summary_validity
        CHECK (expires_at > created_at),

    CONSTRAINT ck_quote_summary_lifecycle_status
        CHECK (lifecycle_status IN ('OPEN', 'ISSUED')),

    CONSTRAINT ck_quote_summary_review_status
        CHECK (
            review_status IN (
                'NOT_REQUIRED',
                'PENDING',
                'APPROVED',
                'REJECTED'
            )
        ),

    -- A review decision always has a decision time, and only decisions do.
    CONSTRAINT ck_quote_summary_review_decision
        CHECK (
            (review_status IN ('APPROVED', 'REJECTED'))
            = (reviewed_at IS NOT NULL)
        ),

    CONSTRAINT ck_quote_summary_market_version
        CHECK (market_version >= 1),

    CONSTRAINT ck_quote_summary_issuance
        CHECK (
            (lifecycle_status = 'ISSUED') = (policy_id IS NOT NULL)
            AND (policy_id IS NULL) = (issued_at IS NULL)
        ),

    CONSTRAINT ck_quote_summary_aggregate_version
        CHECK (aggregate_version >= 1)
);

-- Default listing order (newest first) with a unique tie breaker.
CREATE INDEX idx_quote_summary_created
    ON read_model.quote_summary (created_at DESC, quote_id DESC);

-- OPEN versus EXPIRED filtering only concerns quotes that are not issued.
CREATE INDEX idx_quote_summary_open_expiry
    ON read_model.quote_summary (expires_at, quote_id)
    WHERE lifecycle_status = 'OPEN';

-- Manual review work queues.
CREATE INDEX idx_quote_summary_review
    ON read_model.quote_summary (review_status, created_at DESC, quote_id DESC);

CREATE INDEX idx_quote_summary_business_type
    ON read_model.quote_summary (business_type, created_at DESC, quote_id DESC);

-- Case-insensitive prefix search on the business name.
CREATE INDEX idx_quote_summary_business_name
    ON read_model.quote_summary (LOWER(business_name) text_pattern_ops);

CREATE UNIQUE INDEX uq_quote_summary_policy
    ON read_model.quote_summary (policy_id)
    WHERE policy_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Policy summary: one narrow row per policy for listings and filtering.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.policy_summary (

    policy_id UUID NOT NULL,

    policy_number VARCHAR(40) NOT NULL,

    quote_id UUID NOT NULL,

    business_name VARCHAR(255) NOT NULL,

    business_type VARCHAR(30) NOT NULL,

    start_date DATE NOT NULL,

    end_date DATE NOT NULL,

    currency CHAR(3) NOT NULL,

    -- Highest policy version number created so far. This is NOT the version
    -- in force: a future-dated endorsement is the latest version before it
    -- becomes effective. The effective version is evaluated at query time
    -- from policy_version_view.
    latest_version_number BIGINT NOT NULL,

    -- Sum of every projected premium movement (charges minus refunds). This
    -- is distinct from the annual premium of a policy version.
    net_premium NUMERIC(19, 2) NOT NULL,

    -- Effective date of the outstanding (scheduled, not withdrawn)
    -- cancellation, if any. Whether it is already effective is evaluated
    -- at query time.
    cancellation_effective_date DATE,

    issued_at TIMESTAMPTZ NOT NULL,

    aggregate_version BIGINT NOT NULL,

    last_event_id UUID NOT NULL,

    projected_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_policy_summary
        PRIMARY KEY (policy_id),

    CONSTRAINT uq_policy_summary_policy_number
        UNIQUE (policy_number),

    CONSTRAINT uq_policy_summary_quote
        UNIQUE (quote_id),

    CONSTRAINT ck_policy_summary_business_name
        CHECK (BTRIM(business_name) <> ''),

    CONSTRAINT ck_policy_summary_business_type
        CHECK (BTRIM(business_type) <> ''),

    CONSTRAINT ck_policy_summary_term
        CHECK (end_date >= start_date),

    CONSTRAINT ck_policy_summary_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT ck_policy_summary_latest_version
        CHECK (latest_version_number >= 1),

    CONSTRAINT ck_policy_summary_cancellation_date
        CHECK (
            cancellation_effective_date IS NULL
            OR cancellation_effective_date BETWEEN start_date AND end_date
        ),

    CONSTRAINT ck_policy_summary_aggregate_version
        CHECK (aggregate_version >= latest_version_number)
);

CREATE INDEX idx_policy_summary_issued
    ON read_model.policy_summary (issued_at DESC, policy_id DESC);

-- Date-derived status filters (PENDING, ACTIVE, EXPIRED, ...).
CREATE INDEX idx_policy_summary_term
    ON read_model.policy_summary (start_date, end_date);

CREATE INDEX idx_policy_summary_cancellation
    ON read_model.policy_summary (cancellation_effective_date)
    WHERE cancellation_effective_date IS NOT NULL;

CREATE INDEX idx_policy_summary_business_type
    ON read_model.policy_summary (business_type, issued_at DESC, policy_id DESC);

CREATE INDEX idx_policy_summary_business_name
    ON read_model.policy_summary (LOWER(business_name) text_pattern_ops);

-- ---------------------------------------------------------------------------
-- Policy details: wide per-policy attributes not needed for listings.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.policy_details (

    policy_id UUID NOT NULL,

    market_id VARCHAR(100) NOT NULL,

    market_version INTEGER NOT NULL,

    issued_by UUID NOT NULL,

    issue_reason TEXT NOT NULL,

    -- Latest cancellation request. Stored state is SCHEDULED or WITHDRAWN;
    -- EFFECTIVE is derived from the effective date at query time.
    cancellation_id UUID,

    cancellation_status VARCHAR(20),

    cancellation_effective_date DATE,

    cancellation_requested_at TIMESTAMPTZ,

    cancellation_requested_by UUID,

    cancellation_reason TEXT,

    cancellation_withdrawn_at TIMESTAMPTZ,

    cancellation_withdrawn_by UUID,

    cancellation_withdrawal_reason TEXT,

    aggregate_version BIGINT NOT NULL,

    projected_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_policy_details
        PRIMARY KEY (policy_id),

    CONSTRAINT fk_policy_details_summary
        FOREIGN KEY (policy_id)
        REFERENCES read_model.policy_summary (policy_id),

    CONSTRAINT ck_policy_details_market_version
        CHECK (market_version >= 1),

    CONSTRAINT ck_policy_details_cancellation
        CHECK (
            (
                cancellation_status IS NULL
                AND cancellation_id IS NULL
                AND cancellation_effective_date IS NULL
                AND cancellation_requested_at IS NULL
                AND cancellation_requested_by IS NULL
                AND cancellation_reason IS NULL
                AND cancellation_withdrawn_at IS NULL
                AND cancellation_withdrawn_by IS NULL
                AND cancellation_withdrawal_reason IS NULL
            )
            OR
            (
                cancellation_status = 'SCHEDULED'
                AND cancellation_id IS NOT NULL
                AND cancellation_effective_date IS NOT NULL
                AND cancellation_requested_at IS NOT NULL
                AND cancellation_requested_by IS NOT NULL
                AND cancellation_reason IS NOT NULL
                AND cancellation_withdrawn_at IS NULL
                AND cancellation_withdrawn_by IS NULL
                AND cancellation_withdrawal_reason IS NULL
            )
            OR
            (
                cancellation_status = 'WITHDRAWN'
                AND cancellation_id IS NOT NULL
                AND cancellation_effective_date IS NOT NULL
                AND cancellation_requested_at IS NOT NULL
                AND cancellation_requested_by IS NOT NULL
                AND cancellation_reason IS NOT NULL
                AND cancellation_withdrawn_at IS NOT NULL
                AND cancellation_withdrawn_by IS NOT NULL
                AND cancellation_withdrawal_reason IS NOT NULL
            )
        ),

    CONSTRAINT ck_policy_details_aggregate_version
        CHECK (aggregate_version >= 1)
);

-- ---------------------------------------------------------------------------
-- Policy version history: immutable, one row per contractual version.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.policy_version_view (

    policy_id UUID NOT NULL,

    version_number BIGINT NOT NULL,

    previous_version_number BIGINT,

    insured_value NUMERIC(19, 2) NOT NULL,

    annual_premium NUMERIC(19, 2) NOT NULL,

    currency CHAR(3) NOT NULL,

    effective_date DATE NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,

    created_by UUID NOT NULL,

    reason TEXT NOT NULL,

    aggregate_version BIGINT NOT NULL,

    event_id UUID NOT NULL,

    projected_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_policy_version_view
        PRIMARY KEY (policy_id, version_number),

    CONSTRAINT uq_policy_version_view_event
        UNIQUE (event_id),

    CONSTRAINT fk_policy_version_view_summary
        FOREIGN KEY (policy_id)
        REFERENCES read_model.policy_summary (policy_id),

    CONSTRAINT ck_policy_version_view_version
        CHECK (version_number >= 1),

    CONSTRAINT ck_policy_version_view_previous
        CHECK (
            (version_number = 1 AND previous_version_number IS NULL)
            OR (
                version_number > 1
                AND previous_version_number >= 1
                AND previous_version_number < version_number
            )
        ),

    CONSTRAINT ck_policy_version_view_insured_value
        CHECK (insured_value > 0),

    CONSTRAINT ck_policy_version_view_annual_premium
        CHECK (annual_premium > 0),

    CONSTRAINT ck_policy_version_view_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT ck_policy_version_view_reason
        CHECK (BTRIM(reason) <> ''),

    CONSTRAINT ck_policy_version_view_aggregate_version
        CHECK (aggregate_version >= version_number)
);

-- Effective version lookup: latest effective date, then highest number,
-- among versions effective on or before a date (Policy.getVersionAt).
CREATE INDEX idx_policy_version_view_effective
    ON read_model.policy_version_view (
        policy_id,
        effective_date DESC,
        version_number DESC
    );

-- ---------------------------------------------------------------------------
-- Premium movement history: immutable, one row per ledger movement.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.premium_movement_view (

    movement_id UUID NOT NULL,

    policy_id UUID NOT NULL,

    movement_type VARCHAR(30) NOT NULL,

    amount NUMERIC(19, 2) NOT NULL,

    currency CHAR(3) NOT NULL,

    effective_date DATE NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,

    performed_by UUID NOT NULL,

    reason TEXT NOT NULL,

    policy_version_number BIGINT,

    cancellation_id UUID,

    related_movement_id UUID,

    aggregate_version BIGINT NOT NULL,

    event_id UUID NOT NULL,

    projected_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_premium_movement_view
        PRIMARY KEY (movement_id),

    CONSTRAINT fk_premium_movement_view_summary
        FOREIGN KEY (policy_id)
        REFERENCES read_model.policy_summary (policy_id),

    CONSTRAINT ck_premium_movement_view_type
        CHECK (
            movement_type IN (
                'ISSUE',
                'ENDORSEMENT',
                'CANCELLATION',
                'CANCELLATION_REVERSAL',
                'ADJUSTMENT'
            )
        ),

    CONSTRAINT ck_premium_movement_view_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT ck_premium_movement_view_reason
        CHECK (BTRIM(reason) <> ''),

    CONSTRAINT ck_premium_movement_view_aggregate_version
        CHECK (aggregate_version >= 1),

    CONSTRAINT ck_premium_movement_view_self_reference
        CHECK (
            related_movement_id IS NULL
            OR related_movement_id <> movement_id
        )
);

CREATE INDEX idx_premium_movement_view_history
    ON read_model.premium_movement_view (
        policy_id,
        aggregate_version,
        created_at,
        movement_id
    );

CREATE INDEX idx_premium_movement_view_event
    ON read_model.premium_movement_view (event_id);

-- ---------------------------------------------------------------------------
-- History immutability. Rows may be inserted, never updated or deleted one
-- by one. TRUNCATE stays allowed: it is the rebuild operation.
-- ---------------------------------------------------------------------------

CREATE FUNCTION read_model.prevent_history_mutation()

RETURNS TRIGGER

LANGUAGE plpgsql

AS $$

BEGIN

    RAISE EXCEPTION
        'Read model history in %.% is immutable. Operation % is not allowed.',
        TG_TABLE_SCHEMA,
        TG_TABLE_NAME,
        TG_OP

        USING ERRCODE = '55000';

END;

$$;

CREATE TRIGGER trg_policy_version_view_immutable
BEFORE UPDATE OR DELETE
ON read_model.policy_version_view
FOR EACH ROW
EXECUTE FUNCTION read_model.prevent_history_mutation();

CREATE TRIGGER trg_premium_movement_view_immutable
BEFORE UPDATE OR DELETE
ON read_model.premium_movement_view
FOR EACH ROW
EXECUTE FUNCTION read_model.prevent_history_mutation();

-- ---------------------------------------------------------------------------
-- Inbox: one row per (logical consumer, event id).
--
-- The primary key is the authoritative duplicate check. The row is inserted
-- with INSERT ... ON CONFLICT DO NOTHING in the same transaction as the
-- projection changes, so a rolled back projection never leaves the event
-- marked as processed, and a concurrent duplicate waits on the key and then
-- observes the committed row.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.processed_events (

    consumer_name VARCHAR(100) NOT NULL,

    event_id UUID NOT NULL,

    event_type VARCHAR(100) NOT NULL,

    schema_version INTEGER NOT NULL,

    aggregate_type VARCHAR(100) NOT NULL,

    aggregate_id UUID NOT NULL,

    aggregate_version BIGINT NOT NULL,

    event_sequence INTEGER NOT NULL,

    occurred_at TIMESTAMPTZ NOT NULL,

    correlation_id UUID NOT NULL,

    causation_id UUID NOT NULL,

    routing_key VARCHAR(255) NOT NULL,

    -- ACCEPTED: staged and, once its version was complete, applied.
    -- STALE: its aggregate version had already been applied.
    disposition VARCHAR(20) NOT NULL,

    processed_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_processed_events
        PRIMARY KEY (consumer_name, event_id),

    CONSTRAINT ck_processed_events_consumer
        CHECK (consumer_name ~ '^[a-z][a-z0-9._-]*$'),

    CONSTRAINT ck_processed_events_schema_version
        CHECK (schema_version >= 1),

    CONSTRAINT ck_processed_events_aggregate_version
        CHECK (aggregate_version >= 1),

    CONSTRAINT ck_processed_events_event_sequence
        CHECK (event_sequence >= 1),

    CONSTRAINT ck_processed_events_disposition
        CHECK (disposition IN ('ACCEPTED', 'STALE'))
);

CREATE INDEX idx_processed_events_aggregate
    ON read_model.processed_events (
        consumer_name,
        aggregate_type,
        aggregate_id,
        aggregate_version,
        event_sequence
    );

-- Future retention cleanup. Deleting old inbox rows is safe: a redelivered
-- event of an applied version is still rejected as STALE by the checkpoint.
CREATE INDEX idx_processed_events_processed_at
    ON read_model.processed_events (processed_at);

CREATE FUNCTION read_model.prevent_processed_event_update()

RETURNS TRIGGER

LANGUAGE plpgsql

AS $$

BEGIN

    RAISE EXCEPTION
        'Processed events are immutable.'

        USING ERRCODE = '55000';

END;

$$;

CREATE TRIGGER trg_processed_events_immutable
BEFORE UPDATE
ON read_model.processed_events
FOR EACH ROW
EXECUTE FUNCTION read_model.prevent_processed_event_update();

-- ---------------------------------------------------------------------------
-- Projection checkpoints: last fully applied aggregate version per
-- (consumer, aggregate). The row is also the per-aggregate serialization
-- point: every projection transaction locks it (SELECT ... FOR UPDATE)
-- before reading or writing anything else for that aggregate.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.projection_checkpoints (

    consumer_name VARCHAR(100) NOT NULL,

    aggregate_type VARCHAR(100) NOT NULL,

    aggregate_id UUID NOT NULL,

    last_applied_version BIGINT NOT NULL,

    last_applied_event_id UUID,

    last_applied_at TIMESTAMPTZ,

    created_at TIMESTAMPTZ NOT NULL,

    updated_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_projection_checkpoints
        PRIMARY KEY (consumer_name, aggregate_type, aggregate_id),

    CONSTRAINT ck_projection_checkpoints_consumer
        CHECK (consumer_name ~ '^[a-z][a-z0-9._-]*$'),

    CONSTRAINT ck_projection_checkpoints_version
        CHECK (last_applied_version >= 0),

    CONSTRAINT ck_projection_checkpoints_applied
        CHECK (
            (last_applied_version = 0)
            = (last_applied_event_id IS NULL)
            AND (last_applied_event_id IS NULL)
            = (last_applied_at IS NULL)
        ),

    CONSTRAINT ck_projection_checkpoints_timestamps
        CHECK (updated_at >= created_at)
);

-- A checkpoint advances one version at a time and never moves backwards or
-- changes identity. Only TRUNCATE (rebuild) resets it.
CREATE FUNCTION read_model.protect_projection_checkpoint()

RETURNS TRIGGER

LANGUAGE plpgsql

AS $$

BEGIN

    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION
            'Projection checkpoints cannot be deleted individually.'
            USING ERRCODE = '55000';
    END IF;

    IF NEW.consumer_name <> OLD.consumer_name
        OR NEW.aggregate_type <> OLD.aggregate_type
        OR NEW.aggregate_id <> OLD.aggregate_id
        OR NEW.created_at <> OLD.created_at THEN

        RAISE EXCEPTION
            'Projection checkpoint identity is immutable.'
            USING ERRCODE = '55000';
    END IF;

    IF NEW.last_applied_version <> OLD.last_applied_version + 1 THEN
        RAISE EXCEPTION
            'Projection checkpoint must advance exactly one version (from % to %).',
            OLD.last_applied_version,
            NEW.last_applied_version
            USING ERRCODE = '55000';
    END IF;

    RETURN NEW;

END;

$$;

CREATE TRIGGER trg_projection_checkpoints_protect
BEFORE UPDATE OR DELETE
ON read_model.projection_checkpoints
FOR EACH ROW
EXECUTE FUNCTION read_model.protect_projection_checkpoint();

-- ---------------------------------------------------------------------------
-- Staged events: accepted events of aggregate versions that are not yet
-- complete or not yet next in line. They are durable (they survive restarts
-- and redeliveries are acknowledged once staged) and invisible to queries.
-- A version's staged rows are deleted in the same transaction that applies
-- the version to the read model and advances the checkpoint.
-- ---------------------------------------------------------------------------

CREATE TABLE read_model.projection_staged_events (

    consumer_name VARCHAR(100) NOT NULL,

    aggregate_type VARCHAR(100) NOT NULL,

    aggregate_id UUID NOT NULL,

    aggregate_version BIGINT NOT NULL,

    event_sequence INTEGER NOT NULL,

    event_id UUID NOT NULL,

    event_type VARCHAR(100) NOT NULL,

    schema_version INTEGER NOT NULL,

    occurred_at TIMESTAMPTZ NOT NULL,

    correlation_id UUID NOT NULL,

    causation_id UUID NOT NULL,

    routing_key VARCHAR(255) NOT NULL,

    payload JSONB NOT NULL,

    staged_at TIMESTAMPTZ NOT NULL,

    -- One event per (aggregate version, sequence) slot: a second event for
    -- the same slot is a contract violation, never a silent overwrite.
    CONSTRAINT pk_projection_staged_events
        PRIMARY KEY (
            consumer_name,
            aggregate_type,
            aggregate_id,
            aggregate_version,
            event_sequence
        ),

    CONSTRAINT uq_projection_staged_events_event
        UNIQUE (consumer_name, event_id),

    CONSTRAINT ck_projection_staged_events_aggregate_version
        CHECK (aggregate_version >= 1),

    CONSTRAINT ck_projection_staged_events_event_sequence
        CHECK (event_sequence >= 1),

    CONSTRAINT ck_projection_staged_events_schema_version
        CHECK (schema_version >= 1),

    CONSTRAINT ck_projection_staged_events_payload
        CHECK (jsonb_typeof(payload) = 'object')
);

-- Monitoring of aggregates blocked by a missing version or sequence.
CREATE INDEX idx_projection_staged_events_staged_at
    ON read_model.projection_staged_events (consumer_name, staged_at);

CREATE FUNCTION read_model.prevent_staged_event_update()

RETURNS TRIGGER

LANGUAGE plpgsql

AS $$

BEGIN

    RAISE EXCEPTION
        'Staged events are immutable.'

        USING ERRCODE = '55000';

END;

$$;

CREATE TRIGGER trg_projection_staged_events_immutable
BEFORE UPDATE
ON read_model.projection_staged_events
FOR EACH ROW
EXECUTE FUNCTION read_model.prevent_staged_event_update();
