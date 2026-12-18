CREATE TABLE write_model.policy_versions (

    policy_id UUID NOT NULL,

    version_number BIGINT NOT NULL,

    insured_value NUMERIC(19, 2) NOT NULL,

    annual_premium NUMERIC(19, 2) NOT NULL,

    currency CHAR(3) NOT NULL,

    effective_date DATE NOT NULL,

    created_at TIMESTAMPTZ NOT NULL,

    created_by UUID NOT NULL,

    reason TEXT NOT NULL,

    CONSTRAINT pk_policy_versions
        PRIMARY KEY (
            policy_id,
            version_number
        ),

    CONSTRAINT fk_policy_versions_policy
        FOREIGN KEY (policy_id)
        REFERENCES write_model.policies (id),

    CONSTRAINT fk_policy_versions_created_by
        FOREIGN KEY (created_by)
        REFERENCES write_model.users (id),

    CONSTRAINT chk_policy_versions_version_number
        CHECK (version_number >= 1),

    CONSTRAINT chk_policy_versions_insured_value
        CHECK (insured_value > 0),

    CONSTRAINT chk_policy_versions_annual_premium
        CHECK (annual_premium > 0),

    CONSTRAINT chk_policy_versions_currency
        CHECK (currency ~ '^[A-Z]{3}$'),

    CONSTRAINT chk_policy_versions_reason
        CHECK (length(btrim(reason)) > 0)
);



CREATE INDEX idx_policy_versions_effective_date
    ON write_model.policy_versions (
        policy_id,
        effective_date,
        version_number
    );

CREATE INDEX idx_policy_versions_created_by
    ON write_model.policy_versions (
        created_by
    );


CREATE FUNCTION write_model.prevent_policy_version_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    RAISE EXCEPTION
        'Policy versions are immutable. Operation % is not allowed.',
        TG_OP
        USING ERRCODE = '55000';

END;
$$;


CREATE TRIGGER trg_policy_versions_prevent_mutation
    BEFORE UPDATE OR DELETE
    ON write_model.policy_versions
    FOR EACH ROW
    EXECUTE FUNCTION
        write_model.prevent_policy_version_mutation();


CREATE TRIGGER trg_policy_versions_prevent_truncate
    BEFORE TRUNCATE
    ON write_model.policy_versions
    FOR EACH STATEMENT
    EXECUTE FUNCTION
        write_model.prevent_policy_version_mutation();