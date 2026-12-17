-- Integration event schema version 2 and outbox publication support
-- (Phases 6.21 and 6.22 integration, ADR 0004).
--
-- 1. versionEventCount: every schema-2 envelope declares how many integration
--    events its producing transaction emitted for (aggregate_id,
--    aggregate_version). Schema-1 rows keep NULL and are never rewritten.
-- 2. The outbox immutability trigger also protects the new column. V7 is not
--    modified: the function is replaced here.
-- 3. Projection staging stores the declared count so completeness can be
--    evaluated from staged envelopes alone.
-- 4. Monitoring index for FAILED messages.
-- 5. Unpublished user.* events are retired explicitly (audit-only events,
--    no consumer, no queue binding). They are kept, never deleted.

-- ---------------------------------------------------------------------------
-- 1. Outbox: declared version event count
-- ---------------------------------------------------------------------------

ALTER TABLE write_model.outbox_messages
    ADD COLUMN version_event_count INTEGER;

ALTER TABLE write_model.outbox_messages
    ADD CONSTRAINT ck_outbox_version_event_count
        CHECK (
            version_event_count IS NULL
            OR (
                version_event_count >= 1
                AND event_sequence <= version_event_count
            )
        );

-- Schema 1 never declares a count; schema 2 and later always do.
ALTER TABLE write_model.outbox_messages
    ADD CONSTRAINT ck_outbox_version_event_count_schema
        CHECK (
            (schema_version = 1 AND version_event_count IS NULL)
            OR (schema_version >= 2 AND version_event_count IS NOT NULL)
        );

-- ---------------------------------------------------------------------------
-- 2. Outbox immutability now covers version_event_count
-- ---------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION write_model.protect_outbox_event_data()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF ROW(
        NEW.event_id,
        NEW.event_type,
        NEW.schema_version,
        NEW.aggregate_type,
        NEW.aggregate_id,
        NEW.aggregate_version,
        NEW.event_sequence,
        NEW.version_event_count,
        NEW.occurred_at,
        NEW.correlation_id,
        NEW.causation_id,
        NEW.routing_key,
        NEW.payload
    ) IS DISTINCT FROM ROW(
        OLD.event_id,
        OLD.event_type,
        OLD.schema_version,
        OLD.aggregate_type,
        OLD.aggregate_id,
        OLD.aggregate_version,
        OLD.event_sequence,
        OLD.version_event_count,
        OLD.occurred_at,
        OLD.correlation_id,
        OLD.causation_id,
        OLD.routing_key,
        OLD.payload
    ) THEN
        RAISE EXCEPTION
            'Original outbox event data cannot be modified';
    END IF;

    RETURN NEW;
END;
$$;

-- Outbox rows are never deleted: failed messages stay inspectable and
-- replayable, published ones are the publication record.
CREATE FUNCTION write_model.prevent_outbox_deletion()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION
        'Outbox messages cannot be deleted. Operation % is not allowed.',
        TG_OP;
END;
$$;

CREATE TRIGGER trg_prevent_outbox_deletion
BEFORE DELETE
ON write_model.outbox_messages
FOR EACH ROW
EXECUTE FUNCTION write_model.prevent_outbox_deletion();

-- ---------------------------------------------------------------------------
-- 3. Projection staging: declared version event count
-- ---------------------------------------------------------------------------

ALTER TABLE read_model.projection_staged_events
    ADD COLUMN version_event_count INTEGER;

ALTER TABLE read_model.projection_staged_events
    ADD CONSTRAINT ck_projection_staged_events_version_event_count
        CHECK (
            version_event_count IS NULL
            OR (
                version_event_count >= 1
                AND event_sequence <= version_event_count
            )
        );

-- ---------------------------------------------------------------------------
-- 4. Monitoring of failed messages (manual replay work queue)
-- ---------------------------------------------------------------------------

CREATE INDEX idx_outbox_failed
    ON write_model.outbox_messages (occurred_at, event_id)
    WHERE status = 'FAILED';

-- ---------------------------------------------------------------------------
-- 5. Retire unpublished user.* events
--
-- Schema-1 UserCreated, UserActivated and UserDeactivated events were routed
-- to user.user.* although no queue is bound to user.# and no consumer
-- exists. Publishing them with mandatory routing can only end in UNROUTABLE.
-- They stay in the table (with their original, immutable content) as FAILED
-- with an explicit reason, so they are visible in monitoring and can be
-- replayed once a real consumer and binding exist. The audit log already
-- holds the same facts.
-- ---------------------------------------------------------------------------

UPDATE write_model.outbox_messages
SET status = 'FAILED',
    next_attempt_at = NULL,
    last_error = 'RETIRED_ROUTE: user.* integration events have no consumer '
        || 'and are audit-only since integration event schema 2 (ADR 0004). '
        || 'Retained for inspection; replay only after a consumer is bound.',
    persistence_version = persistence_version + 1
WHERE status = 'PENDING'
  AND routing_key LIKE 'user.%';
