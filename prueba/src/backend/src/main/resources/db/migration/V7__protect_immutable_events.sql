CREATE FUNCTION write_model.prevent_audit_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION
        'Audit events are immutable. Operation % is not allowed.',
        TG_OP;

    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_prevent_audit_mutation
BEFORE UPDATE OR DELETE OR TRUNCATE
ON write_model.audit_events
FOR EACH STATEMENT
EXECUTE FUNCTION write_model.prevent_audit_mutation();

CREATE FUNCTION write_model.protect_outbox_event_data()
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

CREATE TRIGGER trg_protect_outbox_event_data
BEFORE UPDATE
ON write_model.outbox_messages
FOR EACH ROW
EXECUTE FUNCTION write_model.protect_outbox_event_data();