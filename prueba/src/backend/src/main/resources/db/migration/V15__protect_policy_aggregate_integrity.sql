CREATE FUNCTION write_model.protect_policy_root()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF TG_OP = 'DELETE' OR TG_OP = 'TRUNCATE' THEN

        RAISE EXCEPTION
            'Policy history cannot be deleted'
            USING ERRCODE = '55000';

    END IF;

    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.policy_number IS DISTINCT FROM OLD.policy_number
        OR NEW.quote_id IS DISTINCT FROM OLD.quote_id
        OR NEW.business_name IS DISTINCT FROM OLD.business_name
        OR NEW.business_type IS DISTINCT FROM OLD.business_type
        OR NEW.start_date IS DISTINCT FROM OLD.start_date
        OR NEW.end_date IS DISTINCT FROM OLD.end_date
        OR NEW.market_id IS DISTINCT FROM OLD.market_id
        OR NEW.market_version IS DISTINCT FROM OLD.market_version
        OR NEW.issued_at IS DISTINCT FROM OLD.issued_at
        OR NEW.issued_by IS DISTINCT FROM OLD.issued_by
    THEN

        RAISE EXCEPTION
            'Original policy attributes are immutable'
            USING ERRCODE = '55000';

    END IF;

    IF NEW.version <= OLD.version THEN

        RAISE EXCEPTION
            'Policy aggregate version must increase'
            USING ERRCODE = '23514';

    END IF;

    IF NEW.persistence_version <> OLD.persistence_version + 1 THEN

        RAISE EXCEPTION
            'Invalid policy persistence version'
            USING ERRCODE = '23514';

    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_policies_protect_root
    BEFORE UPDATE OR DELETE
    ON write_model.policies
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.protect_policy_root();


CREATE TRIGGER trg_policies_prevent_truncate
    BEFORE TRUNCATE
    ON write_model.policies
    FOR EACH STATEMENT
    EXECUTE FUNCTION
        write_model.protect_policy_root();

CREATE FUNCTION write_model.validate_policy_version_insertion()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE

    policy_record write_model.policies%ROWTYPE;

    previous_version BIGINT;

    initial_currency CHAR(3);

BEGIN

    SELECT *
    INTO STRICT policy_record
    FROM write_model.policies
    WHERE id = NEW.policy_id
    FOR UPDATE;

    IF NEW.effective_date < policy_record.start_date
        OR NEW.effective_date > policy_record.end_date
    THEN

        RAISE EXCEPTION
            'Policy version effective date is outside policy term'
            USING ERRCODE = '23514';

    END IF;

    IF NEW.created_at < policy_record.issued_at THEN

        RAISE EXCEPTION
            'Policy version cannot precede policy issuance'
            USING ERRCODE = '23514';

    END IF;

    SELECT COALESCE(MAX(version_number), 0)
    INTO previous_version
    FROM write_model.policy_versions
    WHERE policy_id = NEW.policy_id;

    IF NEW.version_number <> previous_version + 1 THEN

        RAISE EXCEPTION
            'Policy version numbers must be contiguous'
            USING ERRCODE = '23514';

    END IF;

    IF NEW.version_number = 1 THEN

        IF NEW.effective_date <> policy_record.start_date THEN

            RAISE EXCEPTION
                'Initial version must start with the policy term'
                USING ERRCODE = '23514';

        END IF;

    ELSE

        SELECT currency
        INTO STRICT initial_currency
        FROM write_model.policy_versions
        WHERE policy_id = NEW.policy_id
          AND version_number = 1;

        IF NEW.currency IS DISTINCT FROM initial_currency THEN

            RAISE EXCEPTION
                'Policy currency cannot be changed'
                USING ERRCODE = '23514';

        END IF;

    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_policy_versions_validate_insertion
    BEFORE INSERT
    ON write_model.policy_versions
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.validate_policy_version_insertion();
    
CREATE FUNCTION write_model.validate_cancellation_dates()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE

    policy_record write_model.policies%ROWTYPE;

BEGIN

    SELECT *
    INTO STRICT policy_record
    FROM write_model.policies
    WHERE id = NEW.policy_id
    FOR UPDATE;

    IF NEW.effective_date < policy_record.start_date
        OR NEW.effective_date > policy_record.end_date
    THEN

        RAISE EXCEPTION
            'Cancellation effective date is outside policy term'
            USING ERRCODE = '23514';

    END IF;

    IF NEW.requested_at < policy_record.issued_at THEN

        RAISE EXCEPTION
            'Cancellation cannot precede policy issuance'
            USING ERRCODE = '23514';

    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_cancellation_requests_validate_dates
    BEFORE INSERT
    ON write_model.cancellation_requests
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.validate_cancellation_dates();


CREATE FUNCTION write_model.validate_policy_aggregate(
    target_policy_id UUID
)
RETURNS VOID
LANGUAGE plpgsql
AS $$
DECLARE

    actual_version BIGINT;

    contractual_versions BIGINT;

    cancellation_requests BIGINT;

    withdrawals BIGINT;

    expected_version BIGINT;

BEGIN

    SELECT version
    INTO STRICT actual_version
    FROM write_model.policies
    WHERE id = target_policy_id
    FOR UPDATE;

    SELECT COUNT(*)
    INTO contractual_versions
    FROM write_model.policy_versions
    WHERE policy_id = target_policy_id;

    IF contractual_versions = 0 THEN

        RAISE EXCEPTION
            'Policy must contain an initial contractual version'
            USING ERRCODE = '23514';

    END IF;

    SELECT
        COUNT(*),
        COUNT(withdrawn_at)
    INTO
        cancellation_requests,
        withdrawals
    FROM write_model.cancellation_requests
    WHERE policy_id = target_policy_id;

    expected_version :=
        contractual_versions
        + cancellation_requests
        + withdrawals;

    IF actual_version <> expected_version THEN

        RAISE EXCEPTION
            'Invalid aggregate version for policy %. Expected %, found %',
            target_policy_id,
            expected_version,
            actual_version
            USING ERRCODE = '23514';

    END IF;

END;
$$;

CREATE FUNCTION write_model.validate_policy_aggregate_trigger()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE

    target_policy_id UUID;

BEGIN

    IF TG_TABLE_NAME = 'policies' THEN

        target_policy_id := NEW.id;

    ELSE

        target_policy_id := NEW.policy_id;

    END IF;

    PERFORM write_model.validate_policy_aggregate(
        target_policy_id
    );

    RETURN NEW;

END;
$$;


CREATE CONSTRAINT TRIGGER trg_policies_validate_aggregate
    AFTER INSERT OR UPDATE
    ON write_model.policies
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.validate_policy_aggregate_trigger();


CREATE CONSTRAINT TRIGGER trg_policy_versions_validate_aggregate
    AFTER INSERT
    ON write_model.policy_versions
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.validate_policy_aggregate_trigger();


CREATE CONSTRAINT TRIGGER trg_cancellations_validate_aggregate
    AFTER INSERT OR UPDATE
    ON write_model.cancellation_requests
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.validate_policy_aggregate_trigger();

    


DO $$
DECLARE

    policy_record RECORD;

BEGIN

    FOR policy_record IN

        SELECT id
        FROM write_model.policies
        ORDER BY id

    LOOP

        PERFORM write_model.validate_policy_aggregate(
            policy_record.id
        );

    END LOOP;

END;
$$;