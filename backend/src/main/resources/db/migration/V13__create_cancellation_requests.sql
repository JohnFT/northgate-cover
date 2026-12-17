CREATE TABLE write_model.cancellation_requests (

    id UUID NOT NULL,

    policy_id UUID NOT NULL,

    effective_date DATE NOT NULL,

    requested_at TIMESTAMPTZ NOT NULL,

    requested_by UUID NOT NULL,

    reason TEXT NOT NULL,

    withdrawn_at TIMESTAMPTZ,

    withdrawn_by UUID,

    withdrawal_reason TEXT,

    CONSTRAINT pk_cancellation_requests
        PRIMARY KEY (id),

    CONSTRAINT uq_cancellation_requests_id_policy
        UNIQUE (id, policy_id),

    CONSTRAINT fk_cancellation_requests_policy
        FOREIGN KEY (policy_id)
        REFERENCES write_model.policies (id),

    CONSTRAINT fk_cancellation_requests_requested_by
        FOREIGN KEY (requested_by)
        REFERENCES write_model.users (id),

    CONSTRAINT fk_cancellation_requests_withdrawn_by
        FOREIGN KEY (withdrawn_by)
        REFERENCES write_model.users (id),

    CONSTRAINT chk_cancellation_requests_reason
        CHECK (length(btrim(reason)) > 0),

    CONSTRAINT chk_cancellation_requests_withdrawal
        CHECK (
            (
                withdrawn_at IS NULL
                AND withdrawn_by IS NULL
                AND withdrawal_reason IS NULL
            )
            OR
            (
                withdrawn_at IS NOT NULL
                AND withdrawn_by IS NOT NULL
                AND withdrawal_reason IS NOT NULL
                AND length(btrim(withdrawal_reason)) > 0
            )
        ),

    CONSTRAINT chk_cancellation_requests_withdrawal_time
        CHECK (
            withdrawn_at IS NULL
            OR withdrawn_at >= requested_at
        )
);

CREATE UNIQUE INDEX uq_cancellation_requests_outstanding
    ON write_model.cancellation_requests (policy_id)
    WHERE withdrawn_at IS NULL;


CREATE INDEX idx_cancellation_requests_history
    ON write_model.cancellation_requests (
        policy_id,
        requested_at,
        id
    );

CREATE INDEX idx_cancellation_requests_requested_by
    ON write_model.cancellation_requests (
        requested_by
    );

CREATE INDEX idx_cancellation_requests_withdrawn_by
    ON write_model.cancellation_requests (
        withdrawn_by
    )
    WHERE withdrawn_by IS NOT NULL;

CREATE FUNCTION write_model.protect_cancellation_request()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF TG_OP = 'DELETE' OR TG_OP = 'TRUNCATE' THEN

        RAISE EXCEPTION
            'Cancellation history cannot be deleted'
            USING ERRCODE = '55000';

    END IF;

    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.policy_id IS DISTINCT FROM OLD.policy_id
        OR NEW.effective_date IS DISTINCT FROM OLD.effective_date
        OR NEW.requested_at IS DISTINCT FROM OLD.requested_at
        OR NEW.requested_by IS DISTINCT FROM OLD.requested_by
        OR NEW.reason IS DISTINCT FROM OLD.reason
    THEN

        RAISE EXCEPTION
            'Original cancellation attributes are immutable'
            USING ERRCODE = '55000';

    END IF;

    IF OLD.withdrawn_at IS NOT NULL THEN

        IF NEW.withdrawn_at IS DISTINCT FROM OLD.withdrawn_at
            OR NEW.withdrawn_by IS DISTINCT FROM OLD.withdrawn_by
            OR NEW.withdrawal_reason
                IS DISTINCT FROM OLD.withdrawal_reason
        THEN

            RAISE EXCEPTION
                'An existing withdrawal cannot be modified'
                USING ERRCODE = '55000';

        END IF;

    END IF;

    RETURN NEW;

END;
$$;


CREATE TRIGGER trg_cancellation_requests_protect_mutation
    BEFORE UPDATE OR DELETE
    ON write_model.cancellation_requests
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.protect_cancellation_request();


CREATE TRIGGER trg_cancellation_requests_prevent_truncate
    BEFORE TRUNCATE
    ON write_model.cancellation_requests
    FOR EACH STATEMENT
    EXECUTE FUNCTION
        write_model.protect_cancellation_request();