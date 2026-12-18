-- Who created a quote, for the quote views.
--
-- New quote.quote.created payloads carry createdBy. Outbox events are
-- immutable, so quotes projected before this version are backfilled once from
-- the audit log; a later projection rebuild leaves created_by empty for them.

ALTER TABLE read_model.quote_summary
    ADD COLUMN created_by UUID;

UPDATE read_model.quote_summary AS q
SET created_by = CAST(substring(a.performed_by FROM 'USER:(.*)$') AS UUID)
FROM write_model.audit_events AS a
WHERE a.aggregate_type = 'Quote'
  AND a.action = 'QuoteCreated'
  AND a.aggregate_id = q.quote_id
  AND a.performed_by LIKE 'USER:%';
