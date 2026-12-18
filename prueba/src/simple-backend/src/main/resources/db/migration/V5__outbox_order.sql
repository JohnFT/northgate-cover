-- Events of one change share created_at: publish them in the order they were written
-- (e.g. policy.issued before its premium movements), not in event_id order.
ALTER TABLE outbox ADD COLUMN position BIGSERIAL;
DROP INDEX ix_outbox_pending;
CREATE INDEX ix_outbox_pending ON outbox (position) WHERE published_at IS NULL;
