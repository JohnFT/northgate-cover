CREATE TABLE write_model.outbox_messages (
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
    payload JSONB NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    last_error TEXT,
    locked_until TIMESTAMPTZ,
    claim_token UUID,
    persistence_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT pk_outbox_messages
        PRIMARY KEY (event_id),

    CONSTRAINT uq_outbox_aggregate_event
        UNIQUE (
            aggregate_type,
            aggregate_id,
            aggregate_version,
            event_sequence
        ),

    CONSTRAINT ck_outbox_schema_version
        CHECK (schema_version >= 1),

    CONSTRAINT ck_outbox_aggregate_version
        CHECK (aggregate_version >= 1),

    CONSTRAINT ck_outbox_event_sequence
        CHECK (event_sequence >= 1),

    CONSTRAINT ck_outbox_attempts
        CHECK (attempts >= 0),

    CONSTRAINT ck_outbox_persistence_version
        CHECK (persistence_version >= 0),

    CONSTRAINT ck_outbox_payload
        CHECK (jsonb_typeof(payload) = 'object'),

    CONSTRAINT ck_outbox_status
        CHECK (
            status IN (
                'PENDING',
                'PROCESSING',
                'PUBLISHED',
                'FAILED'
            )
        ),

    CONSTRAINT ck_outbox_publication_state
        CHECK (
            (
                status = 'PENDING'
                AND next_attempt_at IS NOT NULL
                AND published_at IS NULL
                AND locked_until IS NULL
                AND claim_token IS NULL
            )
            OR
            (
                status = 'PROCESSING'
                AND locked_until IS NOT NULL
                AND claim_token IS NOT NULL
                AND published_at IS NULL
                AND attempts > 0
            )
            OR
            (
                status = 'PUBLISHED'
                AND published_at IS NOT NULL
                AND next_attempt_at IS NULL
                AND locked_until IS NULL
                AND claim_token IS NULL
            )
            OR
            (
                status = 'FAILED'
                AND published_at IS NULL
                AND next_attempt_at IS NULL
                AND locked_until IS NULL
                AND claim_token IS NULL
                AND last_error IS NOT NULL
            )
        )
);

CREATE INDEX idx_outbox_pending
    ON write_model.outbox_messages (
        next_attempt_at,
        occurred_at,
        event_id
    )
    WHERE status = 'PENDING';

CREATE INDEX idx_outbox_expired_processing
    ON write_model.outbox_messages (
        locked_until,
        occurred_at,
        event_id
    )
    WHERE status = 'PROCESSING';

CREATE INDEX idx_outbox_correlation
    ON write_model.outbox_messages (correlation_id);