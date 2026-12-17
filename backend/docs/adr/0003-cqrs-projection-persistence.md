# ADR 0003 — CQRS read model and projection persistence (Phase 6.22)

- **Status:** Accepted. Transport, query API and producer fixes completed in ADR 0004 (sections "Integration points with Phase 6.21" and "Producer issues found" are historical).
- **Date:** 2026-12-17
- **Module:** Projection (`com.northgate.insurance.projection`)
- **Migration:** `V22__create_read_model.sql`

## Context

Commands write the normalized write model (`write_model` schema) and append
integration events to the Transactional Outbox in the same transaction.
Phase 6.21 publishes those events to RabbitMQ. Phase 6.22 builds the query
side: denormalized, query-optimized views in the `read_model` schema, fed only
by integration events.

The projection must:

- stay correct under at-least-once delivery, concurrent duplicates and
  out-of-order delivery;
- never show a half-applied aggregate version;
- never read write model state.

What the existing event contract provides (inspected, not changed):

| Envelope field | Producer behavior |
|---|---|
| `eventId` | Domain event id; unique |
| `aggregateType` | `"Quote"` (QuoteIntegrationEventMapper), `"POLICY"` (PolicyIntegrationEventMapper) |
| `aggregateVersion` | Starts at 1, +1 per command; all events of one command share it |
| `eventSequence` | 1..n per (aggregateType, aggregateId, aggregateVersion), assigned by `TransactionalEventProcessor` in emission order |
| `schemaVersion` | 1 for every event |
| `routingKey` | Unique per event kind (`quote.quote.created`, `policy.policy.issued`, …) |
| `payload` | JSON object written by the producer's mapper |

Events per aggregate version:

| Aggregate | Command | seq 1 | seq 2 |
|---|---|---|---|
| Quote | create / approve / reject / issue | `QuoteCreated` / `QuoteApproved` / `QuoteRejected` / `QuoteIssued` | — |
| Policy | issue | `PolicyIssued` | `PolicyPremiumMovementsRegistered` |
| Policy | endorse | `PolicyEndorsed` | `PolicyPremiumMovementsRegistered` |
| Policy | cancel | `CancellationScheduled` | `PolicyPremiumMovementsRegistered` |
| Policy | withdraw cancellation | `CancellationWithdrawn` | `PolicyPremiumMovementsRegistered` |

## Decision summary

| Topic | Decision |
|---|---|
| Owner | New `projection` module; depends only on `shared` and `shared::messaging` |
| Input | `ProjectionEventProcessorInterface.process(ProjectionConsumer, IntegrationEvent)`, transport independent |
| Persistence | JDBC adapters on the surrounding transaction (no JPA, see below) |
| Inbox | `read_model.processed_events`, PK (consumer, event id), `INSERT … ON CONFLICT DO NOTHING` |
| Serialization point | `SELECT … FOR UPDATE` on the (consumer, aggregate) checkpoint row |
| Ordering | Durable staging of every accepted event; apply strictly version by version |
| Completeness | Per-aggregate manifest (lifecycle event → companion events), until the envelope carries an event count |
| Atomicity | One READ_COMMITTED transaction per delivered event: inbox, staging, read model, checkpoint |
| Time-dependent state | Never stored; quote expiry and policy status are evaluated at query time |
| Rebuild | `TRUNCATE` of all read model tables + replay through the same processor |

## Read model schema (V22)

All tables live in `read_model`. Identifiers are `UUID`. Money is
`NUMERIC(19, 2)` plus `CHAR(3)` ISO currency, as in the write model. Business
dates are `DATE` and technical instants are `TIMESTAMPTZ`.

### `quote_summary` (one row per quote)

- **Business data:** business name and type, insured value, annual premium,
  currency, start date.
- **Validity:** `created_at` (event `occurredAt`), `expires_at`.
- **Lifecycle:** `lifecycle_status`, stored as `OPEN` or `ISSUED` only.
  EXPIRED is derived, exactly like `Quote.getStatus(now)`: expired from
  `expires_at` on, inclusive.
- **Review:** `review_status` and `reviewed_at`. A CHECK requires
  `reviewed_at` exactly for APPROVED or REJECTED.
- **Market:** `market_id`, `market_version`.
- **Issuance:** `policy_id`, `issued_at`. A CHECK ties them to ISSUED.
- **Version stamp:** `aggregate_version`, `last_event_id`, `projected_at`.
- **Indexes:**
  - listing: (`created_at DESC`, `quote_id DESC`);
  - open/expired filtering: partial (`expires_at`) where OPEN;
  - review queue: (`review_status`, …);
  - business type: (`business_type`, …);
  - name prefix search: `LOWER(business_name) text_pattern_ops`;
  - unique partial index on `policy_id`.

### `policy_summary` (one narrow row per policy, for listings)

- **Identity:** policy number (unique), quote id (unique), business name and
  type.
- **Term:** `start_date`, `end_date`, `currency`.
- **`latest_version_number`:** the highest version created. It is **not** the
  version in force: a future-dated endorsement is the latest version before
  its effective date.
- **`net_premium`:** the sum of all premium movements (charges minus
  refunds). It is kept apart from the annual premium of a policy version.
- **`cancellation_effective_date`:** the effective date of the *outstanding*
  cancellation, or NULL when there is none or it was withdrawn.
- **Issuance and stamp:** `issued_at` and the version stamp.
- **Indexes:**
  - listing: (`issued_at DESC`, `policy_id DESC`);
  - status filters: (`start_date`, `end_date`), plus a partial index on
    `cancellation_effective_date`;
  - business type and name prefix.

### `policy_details` (1:1 with `policy_summary`)

- Market id and version, `issued_by`, issue reason.
- The **latest** cancellation request: id, stored status (SCHEDULED or
  WITHDRAWN), effective date, requester, reason, and withdrawal data.
  EFFECTIVE is derived from the date. A CHECK makes the cancellation columns
  all-or-nothing per state.

### `policy_version_view` (immutable history)

- One row per contractual version, PK (`policy_id`, `version_number`).
- Columns: previous version number (NULL only for version 1), insured value,
  annual premium, effective date, `created_at`/`created_by`, reason,
  aggregate version and the producing `event_id` (unique).
- Index (`policy_id`, `effective_date DESC`, `version_number DESC`) for
  effective-version lookups.

### `premium_movement_view` (immutable history)

- One row per ledger movement (PK `movement_id`).
- Columns: type, signed amount, effective date, `created_at`,
  `performed_by`, reason, policy version number, cancellation id, related
  movement id, aggregate version and `event_id`.
- Index (`policy_id`, `aggregate_version`, `created_at`, `movement_id`) for
  history pages.

### Infrastructure tables

| Table | Key | Purpose |
|---|---|---|
| `processed_events` | (`consumer_name`, `event_id`) | Inbox. Full envelope metadata (type, schema, aggregate, version, sequence, occurredAt, correlation, causation, routing key), `disposition` (ACCEPTED or STALE), `processed_at` |
| `projection_checkpoints` | (`consumer_name`, `aggregate_type`, `aggregate_id`) | Last fully applied version, its last event id and time. Per-aggregate lock row |
| `projection_staged_events` | (`consumer_name`, `aggregate_type`, `aggregate_id`, `aggregate_version`, `event_sequence`) + unique (`consumer_name`, `event_id`) | Accepted events whose version is not applied yet; full envelope with JSONB payload |

The two extra tables are justified by the requirements:

- **Checkpoints:** stale detection and gap detection need the last applied
  version, independently of inbox retention. The checkpoint row is also the
  per-aggregate lock, so it needs no additional table.
- **Staging:** out-of-order delivery and multi-event versions must survive
  restarts and acknowledgements. Keeping them in broker memory, or
  redelivering until complete, would not.

### Relationships and integrity

```
policy_summary 1 ── 1 policy_details
policy_summary 1 ── * policy_version_view
policy_summary 1 ── * premium_movement_view
quote_summary.policy_id ··· policy_summary.policy_id   (logical only, no FK: different streams)
projection_checkpoints 1 ··· * projection_staged_events (logical, same key prefix)
```

- **Foreign keys** exist only inside `read_model`. A test asserts that no
  foreign key points to another schema.
- **History immutability:** triggers reject `UPDATE` and `DELETE` on
  `policy_version_view` and `premium_movement_view`, and `UPDATE` on
  `processed_events` and `projection_staged_events`. `TRUNCATE` stays allowed
  for rebuilds.
- **Checkpoint protection:** a trigger allows only `last_applied_version + 1`
  and forbids identity changes and row deletes.
- **Policy numbers and quote ids** are unique in `policy_summary`.

### Why JDBC and not JPA entities

The persistence entities (`adapter/out/persistence/entities/*Entity`) are
plain records mapped with JDBC row mappers. They never leave the adapter;
mappers convert them to application models. The reasons are the same as in
ADR 0002, plus two more:

- The protocol relies on the row counts of `ON CONFLICT DO NOTHING` and of
  version-guarded `UPDATE … WHERE aggregate_version = :previous`.
- It relies on a deterministic statement order (lock, inbox, stage, apply,
  advance). Hibernate would reorder flushes and cache rows.
- `spring.jpa.hibernate.ddl-auto=validate` would couple application startup
  to the read model DDL.
- Adapters run on the connection of the surrounding transaction (the JPA
  transaction manager exposes it), like `IdempotencyRepositoryAdapter`.

## Inbox strategy

`ProcessedEventRepositoryAdapter.register` runs
`INSERT … ON CONFLICT (consumer_name, event_id) DO NOTHING` inside the
projection transaction:

- **1 row:** first time; continue.
- **0 rows:** a committed row exists; report DUPLICATE and change nothing.
- **Concurrent duplicates:** a second transaction inserting the same key
  waits on the uncommitted tuple. If the first commits, the second gets 0
  rows. If the first rolls back, the second inserts and processes the event.
  No unique violation is ever raised, so the PostgreSQL transaction is never
  aborted.
- **No check-then-insert:** `contains()` exists for diagnostics only.
- **Per consumer:** deduplication is scoped by logical consumer
  (`ProjectionConsumer.consumerName()`), so independent projections of the
  same event do not interfere.
- **Atomic with the projection:** a failed projection rolls the inbox row
  back with everything else, so the event is redelivered and processed
  again.

Tests cover 16 concurrent deliveries (exactly one registration), a waiting
duplicate after a rollback, rollback of a failed projection, and redelivery.

## Transaction boundaries

`ProjectionEventProcessor.process` owns its transaction (`TransactionTemplate`,
READ_COMMITTED, PROPAGATION_REQUIRED). It throws `IllegalStateException` if
called inside an existing transaction, as `IdempotencyExecutor` does.

1. **Pre-checks, before the transaction:** consumer registered; contract
   supported (`ProjectedEventKind.resolve`: aggregate type, routing key,
   accepted event types, schema version 1). Unsupported events are rejected
   with nothing written.
2. **Lock checkpoint:** `INSERT … ON CONFLICT DO NOTHING` at version 0, then
   `SELECT … FOR UPDATE`. Every transaction of this (consumer, aggregate)
   serializes here on all instances. Under READ_COMMITTED, statements after
   the lock see everything the previous holder committed.
3. **Classify:** `aggregateVersion <= lastAppliedVersion` → STALE, else
   ACCEPTED.
4. **Inbox register:** 0 rows → **DUPLICATE**; return.
5. **STALE:** return with the inbox row recorded and the read model
   untouched.
6. **Stage:** `INSERT … ON CONFLICT DO NOTHING` into the (version, sequence)
   slot. 0 rows means another event id holds the slot: a contract violation
   (`ProjectionIntegrityException`).
7. **Early validation:** if the event's own version can never be complete
   (see below), fail now.
8. **Drain loop:** for `next = lastApplied + 1`, load the staged events,
   evaluate completeness, and stop at the first incomplete version. For a
   complete version: project it, delete its staged rows, and advance the
   checkpoint by one with a version-guarded `UPDATE`. Repeat.
9. **Gap report:** missing versions (nothing staged, bounded to 100) and
   incomplete versions after the checkpoint.

**Commit:** one commit covers the inbox, staging, every applied version and
the checkpoint. Any exception rolls all of it back, so the event stays
unprocessed. The returned outcome (APPLIED, STAGED, DUPLICATE or STALE) is
final and committed; the transport may acknowledge after `process` returns.

**Lock order:** checkpoint row, inbox key, staged rows, read model rows of the
same aggregate. A transaction never locks two aggregates, so projections of
different aggregates run in parallel and cannot deadlock each other.

**Isolation:** READ_COMMITTED suffices because all writes for one aggregate
happen under its checkpoint lock. A deterministic test pauses one delivery
inside its transaction while the other event of the same version arrives;
without `FOR UPDATE` the completion is lost and the test fails (verified by
mutation).

## Event ordering and version tracking

`aggregateVersion` and `eventSequence` are tracked separately:

| Situation | Detection | Outcome |
|---|---|---|
| Same event id again (applied or staged) | Inbox PK | DUPLICATE, no change |
| Version ≤ checkpoint, new event id | Checkpoint | STALE, recorded, no change (also covers redelivery after inbox pruning) |
| Version > checkpoint + 1 | Drain stops at the missing version | STAGED; `missingVersions` reported |
| Sequence gap within a version (e.g. seq 2 without seq 1) | Completeness policy | STAGED; `incompleteVersions` reported |
| Two event ids in one (version, sequence) slot | Staging PK | `ProjectionIntegrityException` (not retryable) |
| Impossible version (endorsement as v1, two lifecycle events, sequence beyond the manifest) | Completeness policy | `ProjectionIntegrityException`, raised as soon as the event arrives |
| Read model row not at `version − 1` when applying | Guarded `UPDATE` (row count) | `ProjectionIntegrityException` |

`StagedEventRepositoryInterface.findStalled(consumer, stagedBefore, limit)`
lists aggregates blocked by a missing version or sequence for monitoring:
last applied version, lowest and highest staged version, and the oldest
staging time.

A version that can never be applied (a poison version) blocks later versions
of *that aggregate only*. This is intentional: skipping it would expose an
inconsistent history.

## Version completeness

**Limitation.** The envelope carries `aggregateVersion` and `eventSequence` but
not the number of events in the version. Without that count, a consumer
cannot tell whether a version is complete. For example, after seq 1 of a
policy version it cannot know whether seq 2 will follow.

**Current solution.** No contract change. `VersionManifestCompletenessPolicy`
encodes, per lifecycle event kind, the companion kinds that the producing
command always emits with it:

- **Quote:** every lifecycle event stands alone (1 event per version).
- **Policy:** `PolicyIssued`, `PolicyEndorsed`, `CancellationScheduled` and
  `CancellationWithdrawn` each require `PolicyPremiumMovementsRegistered`
  (2 events per version).

A version is COMPLETE when all three hold:

- it has exactly one lifecycle event, valid for its position (only the
  initial kind at version 1, and only there);
- it has every required companion and nothing else;
- its sequences are exactly 1..n.

The count therefore varies with the lifecycle event and is not fixed per
aggregate. Anything that can never complete is INVALID.

**Risk.** If a producer starts emitting a different set of events for a
command, the manifest must change in the same release. Until it does, such
versions are rejected as INVALID: the projection stops for that aggregate
loudly instead of applying a partial version.

**Proposal (requires coordination; not implemented).** Add
`versionEventCount` (int ≥ 1) to `IntegrationEvent`. `TransactionalEventProcessor`
already groups events by (aggregateType, aggregateId, aggregateVersion), so it
can set the count for every event of the group once all of them are mapped.

- **Rollout:** introduce schema version 2, or an additive optional field that
  consumers ignore when absent.
- **Effect:** completeness becomes "sequences 1..count present", and the
  manifest remains only as a consistency check.
- **Ownership:** this touches `shared::messaging`, the outbox table (new
  column) and the Phase 6.21 envelope serializer, so it must be agreed with
  Phase 6.21.

## Projection semantics

**Quote.** `QuoteCreated` inserts the row (`createdAt` = event `occurredAt`).
`QuoteApproved` and `QuoteRejected` set the review status and `reviewed_at`.
`QuoteIssued` sets ISSUED, `policy_id` and `issued_at`. Each update requires
the row to be at `version − 1`.

**Policy.** One repository call per version, so the version is written as
one unit:

- **`PolicyIssued` + movements:** summary (`net_premium` = sum of the
  movements), details, version 1 and the movements.
- **`PolicyEndorsed` + movements:**
  - inserts the new version row;
  - sets `latest_version_number`, guarded: it must equal the new number − 1;
  - adds to `net_premium`.
- **`CancellationScheduled` + movements:**
  - stores the cancellation in details, guarded: no outstanding
    cancellation, which mirrors the domain precedence;
  - sets `cancellation_effective_date`;
  - adds the refund.
- **`CancellationWithdrawn` + movements:**
  - marks the cancellation WITHDRAWN, guarded: same cancellation id and
    currently SCHEDULED;
  - clears `cancellation_effective_date`;
  - adds the reversal.
- **Movement checks:** each movement must name the same policy, the same
  aggregate version and the policy's currency (also guarded in SQL).

Nothing is recalculated: amounts, dates and version numbers come from the
payloads.

**Time-dependent evaluation** (`PolicyStatusEvaluator`, `QuoteStatusEvaluator`).
These mirror the aggregates and are pinned by unit tests:

- **Policy status for date *d*:**
  1. PENDING if *d* < start;
  2. CANCELLED if an outstanding cancellation is effective on or before *d*
     (wins over EXPIRED);
  3. EXPIRED if *d* > end;
  4. CANCELLATION_SCHEDULED if a cancellation is outstanding;
  5. otherwise ACTIVE.
- **Version at *d* (within the term):** among versions with effective date
  ≤ *d*, the latest effective date, then the highest version number.
- **Current version:** the version at *d*, only while there is coverage
  (ACTIVE or CANCELLATION_SCHEDULED), like `Policy.getCurrentVersion`.
- **Latest vs. current:** the read model exposes both
  `latestVersionNumber` and `currentVersionNumber`, so they are never
  confused.
- **Search filters:** `PolicyReadModelRepositoryAdapter.search` uses
  sargable SQL predicates equivalent to the evaluator. A test checks every
  status against the evaluator, including the boundary days.
- **Business date:** queries take an explicit `asOf`; the default is today
  in the injected `Clock` zone (UTC), the same derivation the command
  handlers use.

No scheduled job updates statuses.

## Eventual consistency

- **Lag:** the read model trails the write model by outbox publication
  delay plus consumer delay.
- **Freshness:** every row carries `aggregate_version`, `last_event_id` and
  `projected_at`. A client that knows the version its command produced can
  wait until the read model reaches it (read-your-writes).
- **Partial versions are never visible:** queries read only the read model
  tables, never staging, and a version reaches them in a single commit.
- **No cross-aggregate atomicity:** a quote can show ISSUED before its
  policy row exists, or the reverse, because each aggregate is a separate
  stream with its own consumer.

## Projection rebuild strategy

The read model is independently rebuildable: there are no foreign keys to
the write model and no data that cannot be derived from events.

1. Stop the projection consumers (Phase 6.21 listener).
2. `ReadModelMaintenanceInterface.truncateAll()`: a single, transactional
   `TRUNCATE` of the 8 read model tables (inbox, checkpoints and staging
   included). It takes ACCESS EXCLUSIVE locks.
3. Replay the complete event history through
   `ProjectionEventProcessorInterface`. Ordering is not required, because the
   processor stages and orders. Replaying in (aggregate, version, sequence)
   order avoids staging work.
4. Restart the consumers. Events already applied are DUPLICATE or STALE.

**Event source for replay: not yet available.** The projection must not read
write model tables, so replay needs an event history owned by Platform:

- retained or archived Outbox messages (`write_model.outbox_messages` keeps
  the full envelope and payload), exposed through a Platform API; or
- a replayable broker stream.

This is a Phase 6.21 / Platform decision, recorded below.

A zero-downtime variant is a future option: build into a shadow schema, then
swap.

## Module boundaries

`projection/package-info.java` declares
`allowedDependencies = {"shared", "shared::messaging"}`. Modulith `verify()`
passes. `ProjectionArchitectureTest` (ArchUnit, production classes) adds:

- no dependency on `quotation`, `policy`, `ledger`, `identity`, `user`,
  `rating` or `platform`;
- no RabbitMQ or Spring AMQP classes anywhere in the module;
- the application layer does not depend on adapters, JPA, JDBC or Jackson;
- application models are free of Spring and Jakarta;
- no other module uses `projection.internal`;
- the projection never uses the Outbox, the event processor or
  `DomainEventInterface`: it emits no events.

The payload records in `application/models/payloads` are the projection's own
reading of the producers' JSON contracts. They are not shared types. Tests
build events with the real `QuoteIntegrationEventMapper` and
`PolicyIntegrationEventMapper`, so a producer change that breaks the contract
fails the projection tests.

## Integration points with Phase 6.21

| # | Integration point | Owner | Notes |
|---|---|---|---|
| 1 | Message listener per queue: `northgate.quote.projection` → `ProjectionConsumer.QUOTE_SUMMARY`, `northgate.policy.projection` → `POLICY_READ_MODEL` | 6.21 (adapter in `projection/internal/adapter/in/messaging`, or Platform) | Deserialize the envelope into `IntegrationEvent`; call `process` **outside** any transaction; ack after it returns |
| 2 | Envelope deserialization (inverse of `IntegrationEventSerializerInterface`) | 6.21 | Needs a public port (e.g. in `platform::api` or `shared::messaging`) if the listener lives in `projection`; then add it to `allowedDependencies` |
| 3 | Failure policy | 6.21 | `ProjectionException.isRetryable() == false` (integrity, payload, unsupported contract) → reject without requeue → DLQ. Database or lock errors → retry with backoff. Never ack on exception |
| 4 | Ordering | — | Not required from the broker. A single active consumer per queue reduces staging but is not needed for correctness |
| 5 | Replay source for rebuilds | Platform / 6.21 | Outbox retention or archive, plus a replay API ordered by aggregate, version, sequence |
| 6 | `versionEventCount` in the envelope | Shared contract, 6.21 | See "Version completeness" |
| 7 | Producer defects (below) | Quotation | Fix without changing the projection |
| 8 | Monitoring | 6.21 / Ops | Alert on `findStalled` results and DLQ depth |

`OUTBOX_PUBLISHER_ENABLED` remains `false`. No RabbitMQ configuration,
serializer, outbox code or listener was created or changed by this phase.

## Producer issues found (not changed here)

1. **`QuoteRejected.eventType()` returns `"QuoteCreated"`.** The projection
   identifies events by routing key and accepts both `"QuoteCreated"` and
   `"QuoteRejected"` on `quote.quote.rejected`. Any consumer that keys on
   `eventType` would misread rejections as creations.
2. **Aggregate type casing differs:** `"Quote"` vs `"POLICY"`. The projection
   uses the exact values; normalizing them would be a contract change.
3. **Quote review payloads carry only `reviewStatus`.** The reviewer and the
   reason are not published, so the read model stores the decision and its
   time only.
4. **`quote.quote.created` has one `currency` field,** taken from the
   premium. The insured value is assumed to use the same currency, which
   holds because both come from the same market configuration.

## Remaining limitations

**Contract and history**

- Version completeness depends on the manifest until the envelope carries an
  event count.
- `policy_details` keeps only the latest cancellation. Earlier, withdrawn
  cancellations remain visible through `CANCELLATION` and
  `CANCELLATION_REVERSAL` movements, but not as rows of their own.

**Operations**

- No inbox retention job yet. Pruning `processed_events` is safe: old
  redeliveries become STALE through the checkpoint.
- Lock waits on the checkpoint row are unbounded. A transaction-local
  `lock_timeout` (as in ADR 0001 and ADR 0002) can be added if contention
  appears.
- Business-date status evaluation duplicates domain rules. They are pinned
  by tests, but drift is possible if the Policy aggregate changes.

**Queries**

- Offset pagination: deep pages cost O(offset). Keyset pagination is a
  later option.
- Name search is a case-insensitive prefix only; no trigram or full-text
  search (no extension is installed).
- No query API (controllers, authorization) yet.

**Data formats**

- `NUMERIC(19, 2)` excludes 3-decimal currencies, as in the write model.
- Staged payloads are JSONB: semantically equal to the original, not
  byte-identical.

## Testing

All database tests run on a throwaway `postgres:17-alpine` container
(Testcontainers) migrated with every application migration (V1–V22). They
never touch a development database.

| Test class | Covers |
|---|---|
| `ReadModelMigrationTest` | V22 applied; tables; no cross-schema FK; money/date column types; history immutability and truncation; checkpoint trigger; CHECK constraints; unique policy number |
| `ProcessedEventRepositoryAdapterTest` | Dedup, per-consumer scope, metadata, transaction requirement, rollback, 16 concurrent duplicates, waiting duplicate after rollback |
| `ProjectionCheckpointAndStagingAdapterTest` | Checkpoint create/advance/persist, stale advance, row lock serialization, staging order, slot conflict, stalled aggregates |
| `PolicyProjectionProcessorTest` | Atomic version application, movements before lifecycle, out-of-order versions, missing versions and sequence gaps, duplicates and stale events, slot conflict, early invalid rejection, unsupported contracts, rollback and redelivery, malformed payload, version and movement history with date-derived status, withdrawal, search status consistency, concurrent deliveries, deterministic race on one version |
| `QuoteProjectionProcessorTest` | Review and issuance, rejection despite the producer defect, derived expiry, search filters |
| `PolicyStatusEvaluatorTest`, `VersionManifestCompletenessPolicyTest` | Date rules and completeness rules (unit) |
| `ProjectionConfigurationTest` | Spring wiring of the module alone on the container; no listener registered |
| `ProjectionArchitectureTest` | Boundaries listed above |

**Docker.** Tests carry `@Testcontainers(disabledWithoutDocker = true)`: without
a reachable Docker daemon they are **skipped**, not failed.

- **Colima:** set `DOCKER_HOST=unix://$HOME/.colima/default/docker.sock` and
  `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`, or put the
  equivalent in `~/.testcontainers.properties`.
- **CI:** must provide Docker and should treat skipped projection tests as a
  failure.
