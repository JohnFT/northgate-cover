-- Who reviewed a quote and why, for the quote views and the risk review history.
--
-- New quote.quote.approved / quote.quote.rejected payloads carry reviewedBy and
-- reviewReason. Outbox events are immutable, so events published before this
-- version keep neither: the rows they projected are backfilled once from the
-- audit log, which records the actor and reason of every review decision.
-- A later projection rebuild leaves these two columns empty for such events.

ALTER TABLE read_model.quote_summary
    ADD COLUMN reviewed_by UUID,
    ADD COLUMN review_reason TEXT;

UPDATE read_model.quote_summary AS q
SET reviewed_by = CAST(substring(a.performed_by FROM 'USER:(.*)$') AS UUID),
    review_reason = a.reason
FROM write_model.audit_events AS a
WHERE a.aggregate_type = 'Quote'
  AND a.action IN ('QuoteApproved', 'QuoteRejected')
  AND a.aggregate_id = q.quote_id
  AND q.review_status IN ('APPROVED', 'REJECTED')
  AND a.performed_by LIKE 'USER:%';
