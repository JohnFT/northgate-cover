-- Tests only: the main backend's outbox (the columns the initial copy reads).
CREATE TABLE write_model.outbox_messages (
    event_id            UUID PRIMARY KEY,
    event_type          VARCHAR(100) NOT NULL,
    schema_version      INTEGER      NOT NULL,
    aggregate_type      VARCHAR(100) NOT NULL,
    aggregate_id        UUID         NOT NULL,
    aggregate_version   BIGINT       NOT NULL,
    event_sequence      INTEGER      NOT NULL,
    version_event_count INTEGER,
    occurred_at         TIMESTAMPTZ  NOT NULL,
    correlation_id      UUID         NOT NULL,
    causation_id        UUID         NOT NULL,
    routing_key         VARCHAR(255) NOT NULL,
    payload             JSONB        NOT NULL
);
