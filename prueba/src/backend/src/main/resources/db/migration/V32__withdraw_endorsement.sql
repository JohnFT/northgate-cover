ALTER TABLE write_model.policy_versions ADD COLUMN withdrawn_at timestamptz,
    ADD COLUMN withdrawn_by uuid, ADD COLUMN withdrawal_reason text;
ALTER TABLE read_model.policy_version_view ADD COLUMN withdrawn_at timestamptz,
    ADD COLUMN withdrawn_by uuid, ADD COLUMN withdrawal_reason text;

CREATE FUNCTION write_model.protect_version_withdrawal() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.version_number > 1 AND OLD.withdrawn_at IS NULL
       AND NEW.withdrawn_at IS NOT NULL AND NEW.withdrawn_by IS NOT NULL
       AND length(trim(NEW.withdrawal_reason)) > 0
       AND (to_jsonb(NEW) - ARRAY['withdrawn_at','withdrawn_by','withdrawal_reason'])
         = (to_jsonb(OLD) - ARRAY['withdrawn_at','withdrawn_by','withdrawal_reason']) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Policy version is immutable' USING ERRCODE = '55000';
END;
$$;
DROP TRIGGER trg_policy_versions_prevent_mutation ON write_model.policy_versions;
CREATE TRIGGER trg_policy_versions_prevent_mutation BEFORE UPDATE OR DELETE ON write_model.policy_versions
    FOR EACH ROW EXECUTE FUNCTION write_model.protect_version_withdrawal();
DROP TRIGGER trg_policy_version_view_immutable ON read_model.policy_version_view;
CREATE TRIGGER trg_policy_version_view_immutable BEFORE UPDATE OR DELETE ON read_model.policy_version_view
    FOR EACH ROW EXECUTE FUNCTION write_model.protect_version_withdrawal();
CREATE OR REPLACE FUNCTION write_model.validate_policy_aggregate(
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

    SELECT COUNT(*) + COUNT(withdrawn_at)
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

CREATE CONSTRAINT TRIGGER trg_version_withdrawal_validate_aggregate AFTER UPDATE ON write_model.policy_versions
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION write_model.validate_policy_aggregate_trigger();
-- Administrators create users through POST /api/users, an idempotent command.
ALTER TABLE write_model.idempotency_records
    DROP CONSTRAINT ck_idempotency_records_operation;

ALTER TABLE write_model.idempotency_records
    ADD CONSTRAINT ck_idempotency_records_operation
        CHECK (
            operation IN (
                'CREATE_QUOTE',
                'APPROVE_QUOTE',
                'REJECT_QUOTE',
                'ISSUE_POLICY',
                'ENDORSE_POLICY',
                'CANCEL_POLICY',
                'WITHDRAW_CANCELLATION', 'WITHDRAW_ENDORSEMENT',
                'CREATE_USER'
            )
        );
ALTER TABLE write_model.premium_movements DROP CONSTRAINT chk_premium_movement_type, ADD CONSTRAINT chk_premium_movement_type
    CHECK (type IN ('ISSUE','ENDORSEMENT','CANCELLATION','CANCELLATION_REVERSAL','ENDORSEMENT_REVERSAL','ADJUSTMENT'));
ALTER TABLE read_model.premium_movement_view DROP CONSTRAINT ck_premium_movement_view_type, ADD CONSTRAINT ck_premium_movement_view_type
    CHECK (movement_type IN ('ISSUE','ENDORSEMENT','CANCELLATION','CANCELLATION_REVERSAL','ENDORSEMENT_REVERSAL','ADJUSTMENT'));
ALTER TABLE write_model.premium_movements DROP CONSTRAINT chk_premium_movement_amount, ADD CONSTRAINT chk_premium_movement_amount
        CHECK (
            (type = 'ISSUE' AND amount > 0)

            OR (type IN ('ENDORSEMENT','ENDORSEMENT_REVERSAL'))

            OR (type = 'CANCELLATION' AND amount <= 0)

            OR (
                type = 'CANCELLATION_REVERSAL'
                AND amount >= 0
            )

            OR (type = 'ADJUSTMENT' AND amount <> 0)
        );
ALTER TABLE write_model.premium_movements DROP CONSTRAINT chk_premium_movement_references, ADD CONSTRAINT chk_premium_movement_references
        CHECK (

            (
                type = 'ISSUE'
                AND policy_version_number IS NOT NULL
                AND policy_version_number = 1
                AND cancellation_id IS NULL
                AND related_movement_id IS NULL
                AND aggregate_version = 1
            )

            OR

            (
                type = 'ENDORSEMENT_REVERSAL' AND policy_version_number IS NOT NULL AND policy_version_number >= 2 AND cancellation_id IS NULL AND related_movement_id IS NOT NULL AND aggregate_version > 1
            ) OR (
                type = 'ENDORSEMENT'
                AND policy_version_number IS NOT NULL
                AND policy_version_number >= 2
                AND cancellation_id IS NULL
                AND related_movement_id IS NULL
                AND aggregate_version > 1
            )

            OR

            (
                type = 'CANCELLATION'
                AND policy_version_number IS NULL
                AND cancellation_id IS NOT NULL
                AND related_movement_id IS NULL
                AND aggregate_version > 1
            )

            OR

            (
                type = 'CANCELLATION_REVERSAL'
                AND policy_version_number IS NULL
                AND cancellation_id IS NOT NULL
                AND related_movement_id IS NOT NULL
                AND aggregate_version > 1
            )

            OR

            (
                type = 'ADJUSTMENT'
                AND policy_version_number IS NOT NULL
                AND policy_version_number >= 2
                AND cancellation_id IS NULL
                AND related_movement_id IS NOT NULL
                AND aggregate_version > 1
            )
        );
CREATE UNIQUE INDEX uq_endorsement_reversal ON write_model.premium_movements(related_movement_id) WHERE type = 'ENDORSEMENT_REVERSAL';
