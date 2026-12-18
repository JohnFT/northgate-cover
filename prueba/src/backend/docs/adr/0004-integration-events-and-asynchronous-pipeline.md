# ADR 0004: Integration event schema 2 and the asynchronous pipeline (Phases 6.21, 6.23)

- **Status:** Accepted. The four decisions marked **[Approved 2026-12-17]** were confirmed by the developer on
  2026-12-17.
- **Date:** 2026-12-17
- **Modules:** Platform (outbox publication), Projection (consumers, query API), Operations (new), Shared (envelope)
- **Migration:** `V23__integration_event_schema_v2.sql`
- **Supersedes:** ADR 0003 sections "Integration points with Phase 6.21", "Producer issues found" and the
  operational limitations about lock waits and the missing query API.

## Context

Commands append integration events to `write_model.outbox_messages` in their own transaction (ADR 0003).
Nothing published them, and the read model (ADR 0003) had no transport and no query API. Four contract
problems also blocked a safe consumer:

1. `QuoteRejected.eventType()` returned `"QuoteCreated"`.
2. Aggregate types were inconsistent: `"Quote"` and `"POLICY"`.
3. A consumer could not tell when an aggregate version was complete without a hard-coded
   event-type manifest.
4. `user.*` events were written to the outbox, but no queue is bound to `user.#` and there is no consumer.

## Decision summary

| Area | Decision |
|---|---|
| Envelope | **Schema 2** adds `versionEventCount`: the number of integration events of the same aggregate version. Payloads are unchanged. |
| Sequencing | `TransactionalEventProcessor` assigns `eventSequence` only to events a mapper actually publishes, so there are no gaps. It then seals every schema-2 event of a version with the final count. |
| Producer fixes | `QuoteRejected` → `"QuoteRejected"`. Quote aggregate type → `"QUOTE"`. Quote and policy mappers emit schema 2. |
| Legacy events | Schema 1 stays readable forever: the event-type manifest decides completeness, and the `"Quote"` type plus the `"QuoteCreated"` alias on `quote.quote.rejected` are accepted for schema 1 only. |
| User events | **Audit-only** [Approved 2026-12-17]: there are no legitimate integration consumers, so the user and identity mappers publish nothing. V23 retires existing *pending* `user.*` rows as `FAILED` with reason `RETIRED_ROUTE`. It never deletes them, and they can never be replayed through the generic endpoint (`OutboxReplayPolicy`). |
| Publication | Claim with `FOR UPDATE SKIP LOCKED`, a lease and a fencing token, then publish with **correlated publisher confirms plus mandatory returns**. The row is `PUBLISHED` only after a positive confirm without a return. |
| Retry | Exponential backoff with equal jitter, capped. A cycle attempts each message at most once. After `max-attempts` the message becomes `FAILED`. |
| Replay | Only an administrator replays, only a `FAILED` message, with a mandatory reason, audited in the same transaction. The content can never be changed. |
| Consumers | One listener per projection queue. It reuses `ProjectionEventProcessorInterface` (inbox, checkpoint and staging from ADR 0003). Transient database failures are retried in place; everything else goes to the DLQ. |
| Query API | `GET /api/quotes`, `/api/quotes/{id}`, `/api/policies`, `/api/policies/{id}`, `/api/policies/{id}/movements`, guarded by `QUOTE_READ` / `POLICY_READ`. |
| Operations | A new `operations` module holds the administrator endpoints, so that `platform` and `projection` never depend on `identity` (which already depends on `platform::api`). |
| Defaults | Publisher and consumers are **disabled by default**. Readiness does not depend on RabbitMQ. |

## Event envelope (schema 2)

```json
{
  "eventId": "uuid", "eventType": "PolicyIssued", "schemaVersion": 2,
  "aggregateType": "POLICY", "aggregateId": "uuid", "aggregateVersion": 1,
  "eventSequence": 1, "versionEventCount": 2,
  "occurredAt": "2027-01-10T09:00:00Z", "correlationId": "uuid", "causationId": "uuid",
  "routingKey": "policy.policy.issued", "payload": { }
}
```

Invariants, enforced in `IntegrationEvent`, in the database and by the consumer's envelope reader:

- schema 1 ⇔ `versionEventCount` is null;
- schema ≥ 2 ⇔ `versionEventCount` ≥ 1;
- `1 ≤ eventSequence ≤ versionEventCount`;
- all events of one version declare the same count.

Completeness for schema 2 (`DeclaredCountCompletenessPolicy`):

| Condition | Result |
|---|---|
| Mixed schemas in one version, differing counts, or sequence > count | INVALID |
| Fewer events than the count | INCOMPLETE |
| Count reached | Exactly one lifecycle event is required, and only version 1 may carry the initial kind |

The full contract is in `docs/messaging/event-contracts.md` and `docs/messaging/asyncapi.yaml`.

### Why a count and not a manifest

A manifest couples every consumer to the producer's internal event list. A declared count lets the consumer
detect a missing event without knowing which events exist. It is computed after mapping, so audit-only events
never create a gap.

### Why not change the payloads

Payloads did not need to change. Keeping them identical means a schema-2 consumer reuses every payload reader,
and a rebuild over mixed history needs no translation layer.

## Data minimization

Quote review payloads keep only `reviewStatus`. Reviewer and reason stay in the audit log, the system of record
for accountability, and are not broadcast. Outbox inspection endpoints never return payloads.

## Publication (platform)

```
Scheduler (fixed delay, SmartLifecycle)
  └─ OutboxPublisherService.publishPending(keepRunning)
       1. failExhaustedMessages      — rows that ran out of attempts → FAILED
       2. loop: claimNext(lease, maxAttempts, dueBy = cycle start)   [REQUIRES_NEW, SKIP LOCKED]
              publish(event) → PublicationResult                      [outside any transaction]
              CONFIRMED            → markAsPublished(token)           [fenced]
              SERIALIZATION_ERROR  → markAsFailed(token)
              INTERRUPTED          → stop; the lease expires
              retryable            → scheduleRetry(token, backoff) or markAsFailed when exhausted
```

- **Fencing:** every transition locks the row and applies only if the row is still `PROCESSING` under the same
  claim token and the lease has not expired. A late publisher cannot overwrite a newer owner. Ownership loss is
  counted (`northgate.outbox.ownership.lost`).
- **Lease:** must be at least `2 × confirm-timeout + 10s` (validated at startup).
- **Clock:** leases compare database rows written by different instances using each instance's clock. Instances
  must be NTP-synchronized; the 10 s margin absorbs ordinary skew.
- **At-least-once:** a timeout or transport error after the broker accepted the message causes a duplicate on
  retry. Consumers are idempotent by `eventId` (inbox), so duplicates are harmless.
- **Cycle bound (defect found by tests):** a message retried during a cycle is due after the cycle start and
  waits for the next cycle. Before this fix, one cycle during an outage could use up every attempt of a message
  within seconds.

| `PublicationStatus` | Retryable | Possibly delivered |
|---|---|---|
| CONFIRMED | — | yes |
| REJECTED (nack) | yes | no |
| UNROUTABLE (returned) | yes | no |
| TIMEOUT | yes | yes |
| TRANSPORT_ERROR | yes | yes |
| SERIALIZATION_ERROR | no | no |
| INTERRUPTED | no (stop) | yes |

UNROUTABLE is retried, not discarded: a missing binding is an operational error that will be fixed. No catch-all
queue hides unroutable events.

### Message properties

Every message carries:

- `content-type: application/json`, UTF-8, persistent delivery mode;
- `message-id = eventId`, `correlation-id`, `type = eventType`, `app-id = northgate-backend`, and a timestamp;
- headers `x-schema-version`, `x-aggregate-type`, `x-aggregate-id`, `x-aggregate-version`, `x-event-sequence`,
  `x-version-event-count` (schema ≥ 2) and `x-causation-id`.

## Replay of FAILED messages

`POST /api/operations/outbox/{eventId}/replay` with a reason (administrator, `OUTBOX_REPLAY`):

- Only `FAILED` → `PENDING`, and only for routes with an integration consumer. `OutboxReplayPolicy` rejects
  routing keys of the audit-only modules (`user.`, `identity.`) and any row whose `last_error` starts with
  `RETIRED_ROUTE` with 409 `OUTBOX_MESSAGE_NOT_REPLAYABLE`. The row stays unchanged and no audit record is
  written. The failed list flags each message with `replayable`. This supersedes the V23 comment "replay only
  after a consumer is bound": that now needs a code change. Retired history must never reach a consumer that
  did not exist when it was written.
- Attempts are reset to 0 and the message is due immediately. The last error is kept.
  Calling it twice returns 409 `OUTBOX_MESSAGE_NOT_FAILED`, so it is naturally idempotent and needs no
  `Idempotency-Key`.
- The transition and an `OUTBOX_MESSAGE_REPLAYED` audit event are written in one READ_COMMITTED transaction.
  The audit event records the actor, time, reason, previous attempts, previous error, routing key and the
  original aggregate.
- Event content is immutable (trigger since V7, extended to `version_event_count` in V23). Outbox rows can never
  be deleted (`trg_prevent_outbox_deletion`, V23).

**[Approved 2026-12-17]** Resetting attempts to 0 gives a replayed message a full new attempt budget,
because an authorized administrator explicitly decided to replay it. The alternative (a single extra attempt)
was rejected because it fails immediately on the next transient error. The original `eventId` and the
immutable content are preserved. The audit history keeps the actor, reason, timestamp and previous failure
information, verified by `OutboxPublicationIntegrationTest`.

## Consumers (projection)

- `SimpleMessageListenerContainer` per queue, AUTO acknowledgement, not channel-transacted,
  `defaultRequeueRejected=false`, `missingQueuesFatal=false`.
- `IntegrationEventEnvelopeReader` parses strictly:
  - BigDecimal floats and no trailing tokens;
  - a maximum body of 256 KB;
  - required typed fields and a supported schema;
  - a count required for schema ≥ 2;
  - the payload must be an object;
  - `message-id` must equal `eventId`.
- Failure handling:
  - malformed or contract-violating messages → `AmqpRejectAndDontRequeueException` → DLX → DLQ;
  - transient failures (`ProjectionFailureClassifier`: transient Spring exceptions and SQLSTATE `55P03`,
    `40P01`, `40001`, `57014`, `53300` and class `08`) are retried in place with exponential backoff, up to
    `max-attempts` (default 5), then dead-lettered.
  - **[Approved 2026-12-17]** Five bounded retries, then dead-letter routing. A database outage longer than
    the retry window moves messages to the DLQ instead of blocking the queue. The limits are configurable
    (`PROJECTION_CONSUMER_MAX_ATTEMPTS`, range 1–20, and the backoff variables). Moving the DLQ back is safe
    because of the inbox. The shovel procedure in runbook 2 is executed by an automated test. Runbook 7
    describes the production implications of prolonged outages.
- Checkpoint lock waits are bounded (`checkpoint-lock-timeout`, default 5 s, transaction-local `lock_timeout`).
  Timeouts are transient.

## Projection recovery

| Need | Mechanism |
|---|---|
| Detect gaps | `GET /api/operations/projections/stalled` (staged events waiting longer than `stalled-threshold`) |
| Inspect an aggregate | `GET /api/operations/projections/checkpoints/{aggregateId}` |
| Recover a missing event | Replay the FAILED outbox message, or move the DLQ message back to the main queue (inbox makes duplicates harmless) |
| Rebuild everything | `POST /api/operations/projections/rebuild` (audited, synchronous) |

The rebuild works in four steps:

1. Write an audit record.
2. `TRUNCATE` the read model, inbox, checkpoints and staging in one statement.
3. Replay every outbox row in `(occurred_at, event_id)` order through the same processor as the listeners.
   Events no projection consumes are skipped.
4. Report counts and stalled aggregates.

It relies on outbox rows never being deleted. If a retention policy is introduced, rebuilds must read the
archive. One rebuild runs per instance at a time; run it from one instance only.

**Inbox retention:** `read_model.processed_events` grows by one row per projected event and has no automatic
cleanup. Pruning rows older than the broker's maximum redelivery horizon is safe, because older redeliveries are
STALE against the checkpoint. A scheduled job is on the roadmap.

## Query API (6.23)

- **Paging and sorting:**
  - zero-based `page`;
  - `size` defaults to 20, up to `northgate.projection.query.max-page-size` (default 100); larger values
    return 400 `VALIDATION_ERROR`;
  - stable sort: quotes `createdAt DESC, quoteId DESC`, policies `issuedAt DESC, policyId DESC`;
  - exact `totalElements`.
- **Filters:**
  - quotes: `status`, `reviewStatus`, `businessType`, `businessName` (case-insensitive prefix);
  - policies: `status`, `policyNumber` (exact), `businessName`, `businessType`, `quoteId`, `asOf`.
- **Status semantics:** policy statuses are evaluated for a business date (`asOf`, default today in UTC, the
  application clock). `status=ACTIVE` means *in force on that date* [Approved 2026-12-17]. It therefore also returns policies
  whose cancellation is scheduled for a later date, displayed as `CANCELLATION_SCHEDULED`. From the effective
  cancellation date on, such a policy is no longer returned by ACTIVE and is `CANCELLED`
  (`PolicyProjectionProcessorTest#activeFilterKeepsAScheduledCancellationOnlyUntilItsEffectiveDate`). All other
  filters match the displayed status exactly.
- **Consistency:** every view exposes `projectedAggregateVersion` and `projectedAt`. A client that has a
  command's `aggregateVersion` polls until `projectedAggregateVersion ≥` that version. A 404 right after creation
  means "not projected yet".
- **Caching:** responses carry `Cache-Control: no-store` (Spring Security default headers).

## Module boundaries

```
operations ──► identity::api, user::api, platform::api, projection::api, shared::*
projection ──► identity::api, user::api (web adapter only, ArchUnit-enforced), shared::*
platform   ──► shared::*            (never identity: identity → platform::api already)
```

New named interfaces:

- `platform::api`: `OutboxAdministrationInterface` and `IntegrationEventHistoryInterface`, plus models in
  `platform.api.models.outbox`;
- `projection::api`: `ProjectionAdministrationInterface` and its summaries.

The new `onlyTheWebAdapterUsesIdentity` ArchUnit rule refines the projection rule. AMQP stays confined to
`projection.internal.adapter.in.messaging` and its configuration.

## Configuration

| Property | Default | Notes |
|---|---|---|
| `northgate.platform.messaging.publisher.enabled` | `${OUTBOX_PUBLISHER_ENABLED:false}` | |
| `…publisher.batch-size / polling-interval / confirm-timeout / lease-duration` | 20 / 1s / 5s / 30s | lease ≥ 2×confirm + 10s |
| `…publisher.max-attempts / initial-retry-delay / max-retry-delay` | 10 / 1s / 60s | `OUTBOX_PUBLISHER_MAX_ATTEMPTS`, `…_INITIAL_RETRY_DELAY`, `…_MAX_RETRY_DELAY` |
| `northgate.platform.messaging.monitoring.enabled / interval` | true / 30s | refreshes gauges |
| `northgate.projection.consumers.enabled` | `${PROJECTION_CONSUMERS_ENABLED:false}` | |
| `…consumers.concurrency / max-concurrency / prefetch` | 1 / 4 / 10 | |
| `…consumers.max-attempts / initial-backoff / max-backoff` | 5 / 500ms / 8s | in-place transient retry; `PROJECTION_CONSUMER_MAX_ATTEMPTS`, `…_INITIAL_BACKOFF`, `…_MAX_BACKOFF` |
| `northgate.projection.checkpoint-lock-timeout` | 5s | |
| `northgate.projection.stalled-threshold` | 5m | |
| `northgate.projection.query.default-page-size / max-page-size` | 20 / 100 | |

## Observability

| Metric | Type | Tags |
|---|---|---|
| `northgate.outbox.messages` | gauge | `status` |
| `northgate.outbox.oldest.unpublished.age` | gauge (s) | |
| `northgate.outbox.publication` | timer | `status` |
| `northgate.outbox.retries` | counter | |
| `northgate.outbox.failures` | counter | `reason` |
| `northgate.outbox.ownership.lost` | counter | `transition` |
| `northgate.outbox.exhausted.recovered` | counter | |
| `northgate.outbox.replays` | counter | |

Logs carry `eventId` and `correlationId` in MDC. Suggested alerts:

- FAILED > 0;
- oldest unpublished age above a few minutes while the publisher is enabled;
- DLQ depth > 0;
- stalled aggregates > 0.

## Consequences

- Consumers can verify completeness without knowledge of producer internals, and legacy history stays usable.
- The broker can be down without affecting commands or readiness. Events accumulate in the outbox and are
  published on recovery.
- Duplicates are expected and harmless. Ordering is not required from the broker.
- Operations gain audited, least-privilege tools. Nothing is silently dropped: failures end in `FAILED` rows or
  the DLQ.
- The outbox grows without bound until an archive strategy exists (roadmap).

## Alternatives considered

| Alternative | Why not |
|---|---|
| Transactional publish inside the command | Couples availability of commands to the broker. Two-phase commit is unavailable. |
| Debezium/CDC | Extra infrastructure; out of scope for the assessment. |
| Catch-all queue for unroutable events | Hides misconfiguration. Explicitly disallowed. |
| Keep publishing `user.*` with a dummy queue | Publishes personal data nobody consumes. |
| Spring Retry interceptor with requeue | Requeue loops starve the queue. In-place bounded retry plus DLQ is explicit. |
| Authorization inside `platform` | Creates a `platform → identity → platform` cycle. |

## Testing

| Area | Tests |
|---|---|
| Unit | `IntegrationEventTest`, `TransactionalEventProcessorTest`, `RetryBackoffPolicyTest`, `PublicationResultTest`, `OutboxPublisherServiceTest`, `DeclaredCountCompletenessPolicyTest`, `IntegrationEventEnvelopeReaderTest`, `EventContractRegressionTest` |
| PostgreSQL | `IntegrationEventSchemaV2MigrationTest` (V23 on existing rows), outbox fencing and immutability in `OutboxPublicationIntegrationTest` |
| RabbitMQ | `OutboxPublicationIntegrationTest` (outage and recovery, confirms, unroutable, persistent properties), `ProjectionDeliveryEndToEndTest` (duplicates, out of order, legacy schema, DLQ) |
| End to end | `PolicyLifecycleEndToEndTest`, `QueryAndOperationsApiTest`, `IdempotentCommandConcurrencyTest`, `AuthenticationFlowTest`, `OpenApiDocumentationTest` |
