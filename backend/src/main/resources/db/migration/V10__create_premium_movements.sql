CREATE TABLE write_model.premium_movements (

    id UUID PRIMARY KEY,

    policy_id UUID NOT NULL,

    type VARCHAR(30) NOT NULL,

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

    CONSTRAINT fk_premium_movement_user
        FOREIGN KEY (performed_by)
        REFERENCES write_model.users(id),

    CONSTRAINT uq_premium_movement_id_policy
        UNIQUE (id, policy_id),

    CONSTRAINT fk_premium_movement_related
        FOREIGN KEY (related_movement_id, policy_id)
        REFERENCES write_model.premium_movements(id, policy_id)
);

ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT chk_premium_movement_type
        CHECK (
            type IN (
                'ISSUE',
                'ENDORSEMENT',
                'CANCELLATION',
                'CANCELLATION_REVERSAL',
                'ADJUSTMENT'
            )
        ),

    ADD CONSTRAINT chk_premium_movement_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    ADD CONSTRAINT chk_premium_movement_reason
        CHECK (LENGTH(TRIM(reason)) > 0),

    ADD CONSTRAINT chk_premium_movement_aggregate_version
        CHECK (aggregate_version >= 1),

    ADD CONSTRAINT chk_premium_movement_policy_version
        CHECK (
            policy_version_number IS NULL
            OR (
                policy_version_number >= 1
                AND policy_version_number <= aggregate_version
            )
        ),

    ADD CONSTRAINT chk_premium_movement_self_reference
        CHECK (
            related_movement_id IS NULL
            OR related_movement_id <> id
        );

ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT chk_premium_movement_amount
        CHECK (
            (type = 'ISSUE' AND amount > 0)

            OR (type = 'ENDORSEMENT')

            OR (type = 'CANCELLATION' AND amount <= 0)

            OR (
                type = 'CANCELLATION_REVERSAL'
                AND amount >= 0
            )

            OR (type = 'ADJUSTMENT' AND amount <> 0)
        );


ALTER TABLE write_model.premium_movements

    ADD CONSTRAINT chk_premium_movement_references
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


CREATE UNIQUE INDEX uq_premium_movement_issue

    ON write_model.premium_movements (policy_id)

    WHERE type = 'ISSUE';

CREATE UNIQUE INDEX uq_premium_movement_endorsement

    ON write_model.premium_movements (
        policy_id,
        policy_version_number
    )

    WHERE type = 'ENDORSEMENT';

CREATE UNIQUE INDEX uq_premium_movement_cancellation

    ON write_model.premium_movements (
        policy_id,
        cancellation_id
    )

    WHERE type = 'CANCELLATION';

CREATE UNIQUE INDEX uq_premium_movement_reversal

    ON write_model.premium_movements (
        related_movement_id
    )

    WHERE type = 'CANCELLATION_REVERSAL';

CREATE UNIQUE INDEX uq_premium_movement_adjustment

    ON write_model.premium_movements (
        related_movement_id,
        aggregate_version
    )

    WHERE type = 'ADJUSTMENT';



CREATE INDEX idx_premium_movements_policy_history

    ON write_model.premium_movements (
        policy_id,
        aggregate_version,
        created_at,
        id
    );


CREATE INDEX idx_premium_movements_policy_effective_date

    ON write_model.premium_movements (
        policy_id,
        effective_date
    );


CREATE INDEX idx_premium_movements_related

    ON write_model.premium_movements (
        related_movement_id
    )

    WHERE related_movement_id IS NOT NULL;


CREATE FUNCTION write_model.prevent_premium_movement_mutation()

RETURNS TRIGGER

LANGUAGE plpgsql

AS $$

BEGIN

    RAISE EXCEPTION
        'Premium movements are immutable. Operation % is not allowed.',
        TG_OP

        USING ERRCODE = '55000';

END;

$$;


CREATE TRIGGER trg_premium_movements_immutable

BEFORE UPDATE OR DELETE

ON write_model.premium_movements

FOR EACH ROW

EXECUTE FUNCTION
    write_model.prevent_premium_movement_mutation();


CREATE TRIGGER trg_premium_movements_no_truncate

BEFORE TRUNCATE

ON write_model.premium_movements

FOR EACH STATEMENT

EXECUTE FUNCTION
    write_model.prevent_premium_movement_mutation();