-- Two-way sync with the main backend.

-- Aggregate versions, numbered like the main backend (quote: create 1, +1 per review/issue;
-- policy: issue 1, +1 per endorsement, cancellation and withdrawal).
ALTER TABLE quotes ADD COLUMN version BIGINT NOT NULL DEFAULT 1;
ALTER TABLE policies ADD COLUMN version BIGINT NOT NULL DEFAULT 1;

-- Events this backend produced, written in the same transaction as the change.
CREATE TABLE outbox (
    event_id     UUID PRIMARY KEY,
    routing_key  VARCHAR(100) NOT NULL,
    body         TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX ix_outbox_pending ON outbox (created_at) WHERE published_at IS NULL;

-- Events of the main backend already applied here.
CREATE TABLE processed_events (
    event_id     UUID PRIMARY KEY,
    routing_key  VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ  NOT NULL
);
