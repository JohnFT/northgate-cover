-- Fields the main backend's API returns and the simple schema did not keep.
ALTER TABLE quotes ADD COLUMN issued_at TIMESTAMPTZ;
UPDATE quotes q SET issued_at = p.issued_at FROM policies p WHERE p.id = q.policy_id;

-- Aggregate version of the policy when the version / movement was recorded.
ALTER TABLE policy_versions ADD COLUMN aggregate_version BIGINT NOT NULL DEFAULT 1;
ALTER TABLE premium_movements ADD COLUMN aggregate_version BIGINT NOT NULL DEFAULT 1;
