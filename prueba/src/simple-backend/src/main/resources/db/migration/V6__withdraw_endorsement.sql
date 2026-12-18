-- A pending endorsement can be withdrawn before it takes effect (it then never applies).
ALTER TABLE policy_versions ADD COLUMN withdrawn_at timestamptz,
    ADD COLUMN withdrawn_by uuid, ADD COLUMN withdrawal_reason text;
