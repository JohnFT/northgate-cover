# Integration event contracts

Source of truth: the producer mappers (`QuoteIntegrationEventMapper`, `PolicyIntegrationEventMapper`) and the
consumer contract (`ProjectedEventKind`). Design rationale: ADR 0004. Machine-readable version: `asyncapi.yaml`.

## Topology

| Element | Name | Type | Notes |
|---|---|---|---|
| Events exchange | `northgate.events` | topic, durable | All integration events |
| Dead-letter exchange | `northgate.dlx` | direct, durable | |
| Quote projection queue | `northgate.quote.projection` | durable, bound `quote.#` | DLX `northgate.dlx`, DL key `quote.projection.failed` |
| Policy projection queue | `northgate.policy.projection` | durable, bound `policy.#` | DLX `northgate.dlx`, DL key `policy.projection.failed` |
| Quote DLQ | `northgate.quote.projection.dlq` | durable | bound to `quote.projection.failed` |
| Policy DLQ | `northgate.policy.projection.dlq` | durable | bound to `policy.projection.failed` |
| Simple backend import queue | `northgate.sync.from-simple` | durable, bound `simple.#` | DLX `northgate.dlx`, DL key `sync.from-simple.failed`; only with `SIMPLE_SYNC_ENABLED` |
| Simple backend sync queue | `northgate.simple.sync` | durable, bound `quote.#`, `policy.#` | declared and consumed by the simple backend |

### Sync with the simple backend

`prueba/src/simple-backend` publishes the same envelope and payloads, with the routing key prefixed
`simple.` so the projections never read them directly. The `sync` module imports each one into the write
model and the outbox, in one transaction and with the same event id; the outbox publisher then emits it
under the canonical routing key, and the projections handle it like any local event. Its own users do not
exist here: their ids are replaced by the technical user `simple-backend-sync` (V30), in rows and payloads.

Declared by the application (`RabbitMQConfiguration`) when it first connects. There is no queue for `user.#`:
user and identity events are audit-only (ADR 0004, approved 2026-12-17). Historical `user.*` outbox rows are
kept, and the replay endpoint rejects them (`OUTBOX_MESSAGE_NOT_REPLAYABLE`).

## Envelope

| Field | Type | Schema 1 | Schema 2 |
|---|---|---|---|
| `eventId` | UUID | ✔ | ✔ also AMQP `message-id` |
| `eventType` | string | ✔ (`QuoteCreated` on rejections, legacy defect) | ✔ |
| `schemaVersion` | int | 1 | 2 |
| `aggregateType` | string | `Quote` / `POLICY` | `QUOTE` / `POLICY` |
| `aggregateId` | UUID | ✔ | ✔ |
| `aggregateVersion` | long ≥ 1 | ✔ | ✔ |
| `eventSequence` | int ≥ 1 | ✔ | ✔ gap-free per version |
| `versionEventCount` | int ≥ 1 | absent | **required**, same for all events of a version |
| `occurredAt` | ISO-8601 instant | ✔ | ✔ |
| `correlationId`, `causationId` | UUID | ✔ | ✔ |
| `routingKey` | string | ✔ | ✔ |
| `payload` | JSON object | ✔ | ✔ unchanged from schema 1 |

Amounts are JSON numbers to be read as decimals (never binary floats), paired with an ISO 4217 `currency`.

## Events

| Routing key | eventType | Events per version | Payload fields |
|---|---|---|---|
| `quote.quote.created` | `QuoteCreated` | 1 (version 1) | `businessName`, `businessType`, `insuredValue`, `annualPremium`, `currency`, `startDate`, `expiredAt`, `status` (`OPEN`), `reviewStatus`, `marketId`, `marketVersion`, `createdBy`, `businessIdType`, `businessIdNumber` (both optional) |
| `quote.quote.approved` | `QuoteApproved` | 1 | `reviewStatus`, `reviewedBy`, `reviewReason` |
| `quote.quote.rejected` | `QuoteRejected` | 1 | `reviewStatus`, `reviewedBy`, `reviewReason` |
| `quote.quote.issued` | `QuoteIssued` | 1 | `policyId`, `status` |
| `policy.policy.issued` | `PolicyIssued` | 2 (with movements; version 1) | `policyId`, `quoteId`, `policyNumber`, `businessName`, `businessType`, `insuredValue`, `annualPremium`, `currency`, `startDate`, `endDate`, `versionNumber`, `marketId`, `marketVersion`, `issuedAt`, `issuedBy`, `reason` |
| `policy.policy.endorsed` | `PolicyEndorsed` | 2 | `policyId`, `versionNumber`, `previousVersionNumber`, `previousInsuredValue`, `newInsuredValue`, `previousAnnualPremium`, `newAnnualPremium`, `currency`, `effectiveDate`, `performedBy`, `reason` |
| `policy.cancellation.scheduled` | `CancellationScheduled` | 2 | `policyId`, `cancellationId`, `effectiveDate`, `requestedAt`, `requestedBy`, `reason` |
| `policy.cancellation.withdrawn` | `CancellationWithdrawn` | 2 | `policyId`, `cancellationId`, `effectiveDate`, `withdrawnAt`, `withdrawnBy`, `withdrawalReason` |
| `policy.premium.movements.registered` | `PolicyPremiumMovementsRegistered` | (financial part of the above) | `policyId`, `movementCount`, `movements[]`: `movementId`, `policyId`, `type`, `amount`, `currency`, `effectiveDate`, `createdAt`, `performedBy`, `reason`, `policyVersionNumber`, `cancellationId`, `relatedMovementId`, `aggregateVersion` |

Each policy command produces one lifecycle event (sequence 1) and one `PolicyPremiumMovementsRegistered`
(sequence 2), both declaring `versionEventCount = 2`.

The quote write model marks a quote as issued in a separate command of the quote aggregate. `quote.quote.issued`
is therefore a separate version of the quote.

## Consumer obligations

1. Deduplicate by `eventId` (at-least-once delivery).
2. Do not rely on broker ordering: use `aggregateVersion` and `eventSequence`, and apply a version only when
   complete (`versionEventCount`, or the event-type manifest for schema 1).
3. Reject unsupported `schemaVersion` values to the DLQ; never drop them.
4. Treat unknown payload fields as additive (ignore them). Removing or renaming a field requires a new schema
   version.

## Evolution rules

| Change | Allowed in place? |
|---|---|
| Add an optional payload field | Yes |
| Add a new event type on a new routing key | Yes (unbound keys are UNROUTABLE and stay in the outbox until bound) |
| Rename or remove a field, change a type or meaning | No: new `schemaVersion`; consumers must support both during the transition |
| Change `aggregateType` or routing keys | No: contract change, as done once in schema 2 with legacy aliases |
