ALTER TABLE policy_versions ADD COLUMN withdrawn_at timestamptz,
    ADD COLUMN withdrawn_by uuid, ADD COLUMN withdrawal_reason text;
CREATE TABLE endorsement_withdrawals (
    actor uuid NOT NULL, request_key uuid NOT NULL, policy_id uuid NOT NULL, version_number bigint NOT NULL,
    reason text NOT NULL, aggregate_version bigint NOT NULL, effective_date date NOT NULL,
    status text NOT NULL, amount numeric(19,2) NOT NULL, currency text NOT NULL,
    PRIMARY KEY(actor, request_key)
);
