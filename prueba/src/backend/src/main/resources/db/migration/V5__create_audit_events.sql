CREATE TABLE write_model.audit_events (
    event_id UUID NOT NULL,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    aggregate_version BIGINT NOT NULL,
    action VARCHAR(100) NOT NULL,
    performed_by VARCHAR(150),
    reason TEXT,
    occurred_at TIMESTAMPTZ NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,

    CONSTRAINT pk_audit_events
        PRIMARY KEY (event_id),

    CONSTRAINT ck_audit_aggregate_version
        CHECK (aggregate_version >= 1),

    CONSTRAINT ck_audit_aggregate_type
        CHECK (TRIM(aggregate_type) <> ''),

    CONSTRAINT ck_audit_action
        CHECK (TRIM(action) <> ''),

    CONSTRAINT ck_audit_metadata
        CHECK (jsonb_typeof(metadata) = 'object')
);

CREATE INDEX idx_audit_events_aggregate
    ON write_model.audit_events (
        aggregate_type,
        aggregate_id,
        aggregate_version
    );

CREATE INDEX idx_audit_events_occurred_at
    ON write_model.audit_events (occurred_at DESC);

CREATE INDEX idx_audit_events_performed_by
    ON write_model.audit_events (performed_by);