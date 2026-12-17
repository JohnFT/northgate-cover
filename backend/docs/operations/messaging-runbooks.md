# Messaging and read model runbooks

Applies to ADR 0004. All endpoints below require an administrator bearer token. Never paste tokens into
tickets or chat.

## 0. Enabling the pipeline

| Variable | Effect |
|---|---|
| `OUTBOX_PUBLISHER_ENABLED=true` | This instance publishes outbox messages. It may run on several instances (SKIP LOCKED plus fencing). |
| `PROJECTION_CONSUMERS_ENABLED=true` | This instance consumes the projection queues. |

Readiness (`/actuator/health/readiness`) checks only the application state and the database. A RabbitMQ outage
never takes instances out of service: commands keep writing to the outbox.

## 1. FAILED outbox messages

**Signal:** `northgate.outbox.messages{status="FAILED"} > 0`, or `GET /api/operations/outbox` shows `failed > 0`.

1. `GET /api/operations/outbox/failed?limit=50`. Each entry has `lastError` and `replayable`:

   | Error prefix | Usual cause | Fix before replay |
   |---|---|---|
   | `UNROUTABLE` | No queue bound to the routing key | Restore the binding (topology is declared at startup; restart one instance or declare manually) |
   | `REJECTED` | Broker nack (resource alarm, policy) | Clear the broker alarm |
   | `TIMEOUT`, `TRANSPORT_ERROR` | Broker unreachable or slow | Restore connectivity |
   | `SERIALIZATION_ERROR` | Defect: the stored event cannot be serialized | Fix the code; replay after deploying |
   | `RETIRED_ROUTE` | `user.*` event retired by V23 (audit-only) | **Not replayable** (`replayable: false`); leave it FAILED |

2. Replay each message with `replayable: true`:
   `POST /api/operations/outbox/{eventId}/replay` with `{"reason": "<ticket and cause>"}`. This requires the
   `OUTBOX_REPLAY` permission (ADMIN).
   - The message keeps its `eventId` and its immutable content (a trigger blocks content changes). Only the
     publication state changes: PENDING, `attempts = 0`, due immediately.
   - The same transaction writes an immutable audit record (`OUTBOX_MESSAGE_REPLAYED`) containing:
     - actor (`performed_by`);
     - `reason`;
     - timestamp (`occurred_at`);
     - `previousAttempts` and `previousError` in `metadata`, plus the event type, routing key, aggregate and
       correlation id.
   - The response gives `auditEventId`, `previousAttempts`, `previousError` and `replayedAt`.
   - 409 `OUTBOX_MESSAGE_NOT_FAILED`: the message was already replayed or published; nothing to do.
   - 409 `OUTBOX_MESSAGE_NOT_REPLAYABLE`: the routing key belongs to an audit-only module (`user.*`,
     `identity.*`) or the row was retired (`RETIRED_ROUTE`). It stays FAILED, unchanged, with no audit record.
     Making these replayable needs a code change (`OutboxReplayPolicy`) plus a real consumer and binding.
     Retired rows must never be replayed into a consumer that did not exist when they were written.
3. Watch `pending` decrease and `northgate.outbox.replays` increase.

Messages are never deleted or edited: a trigger blocks deletes, and event columns are immutable. If an event
must not be published at all, leave it FAILED and document why.

## 2. Messages in a DLQ

**Signal:** `northgate.quote.projection.dlq` or `northgate.policy.projection.dlq` depth > 0.
Logs show `Dead-lettering` with the `messageId` and the cause.

1. Inspect without consuming: in the management UI, use *Get messages* with **Ack mode: Nack message requeue
   true**. Note `message_id`, the `x-schema-version` header, the routing key and the `x-death` header.
2. Classify the message using the log line for its `messageId`:
   - *Transient failure that outlasted the retry budget* (database outage or lock timeouts): once the database
     is healthy, move the message back (step 3).
   - *Malformed or unsupported schema:* a producer or consumer version mismatch. Deploy a consumer that
     supports the schema first. Moving it back earlier only dead-letters it again, which is harmless.
   - *Permanent projection failure (integrity):* a defect or corrupted history. Investigate the aggregate
     (runbook 3) before moving anything.
3. Move the messages back with a self-deleting dynamic shovel. The commands below were executed by the
   automated test `ProjectionDeliveryEndToEndTest#deadLetteredMessagesAreRecoveredWithTheDocumentedShovelProcedure`
   (RabbitMQ 4.2), which shows the dead-lettered event being projected afterwards.

   ```sh
   # Once per broker. The shovel plugins are NOT enabled in the docker-compose broker by default.
   rabbitmq-plugins enable rabbitmq_shovel rabbitmq_shovel_management

   # VHOST is the broker virtual host (docker-compose default: northgate; URL-encode "/" as %2F).
   rabbitmqctl set_parameter -p northgate shovel quote-dlq-recovery '{
     "src-protocol": "amqp091", "src-uri": "amqp:///northgate", "src-queue": "northgate.quote.projection.dlq",
     "dest-protocol": "amqp091", "dest-uri": "amqp:///northgate", "dest-queue": "northgate.quote.projection",
     "ack-mode": "on-confirm", "src-delete-after": "queue-length"}'

   # The shovel deletes itself after moving the messages present when it started.
   rabbitmqctl list_parameters -p northgate      # quote-dlq-recovery disappears when done
   ```

   For the policy queue, use `northgate.policy.projection.dlq` → `northgate.policy.projection`. With
   `rabbitmq_shovel_management` enabled, the UI's *Move messages* box on the DLQ page does the same thing.
4. Verify:
   - the DLQ depth is 0, or only messages classified as not yet fixable remain;
   - `GET /api/operations/projections/stalled` is empty.

Moving messages is safe to repeat:

- duplicates are reported as DUPLICATE by the inbox;
- older versions are reported as STALE by the checkpoint;
- a message that fails again is dead-lettered again, never dropped.

Never purge a DLQ. A message that cannot be recovered is covered by a rebuild (runbook 4), because the outbox
keeps every event.

## 3. Stalled aggregates

**Signal:** `GET /api/operations/projections/stalled` is not empty. Events of a later version are staged, but a
version or sequence is missing for longer than `stalled-threshold` (5 min).

1. `GET /api/operations/projections/checkpoints/{aggregateId}` shows `lastAppliedVersion`.
2. The missing version is `lastAppliedVersion + 1`. Find its outbox rows:
   `SELECT event_id, status, last_error FROM write_model.outbox_messages WHERE aggregate_id = ? AND aggregate_version = ?;`
3. Act on the status:
   - FAILED: runbook 1.
   - PENDING: the publisher is disabled or behind.
   - PUBLISHED: look in the DLQ (runbook 2).
4. If the event is lost everywhere, rebuild (runbook 4).

## 4. Read model rebuild

Use after a projection defect is fixed, after data loss in `read_model`, or when a stalled aggregate cannot be
recovered.

1. Prefer a low-traffic window. Queries return partial data until the rebuild finishes.
2. `POST /api/operations/projections/rebuild` with `{"reason": "..."}` on **one** instance. It is synchronous;
   the response reports events read, replayed and skipped, plus stalled aggregates.
3. Consumers may stay enabled: concurrent deliveries become duplicates or are staged.
4. Verify that `GET /api/operations/projections/stalled` is empty and spot-check a few aggregates.

The rebuild replays the outbox history, so it is complete only while outbox rows are retained (no archive
exists today).

## 5. Inbox growth

`read_model.processed_events` has one row per projected event and no automatic cleanup. If its size matters,
rows older than the longest possible redelivery (DLQ retention plus replay window) can be deleted safely: older
redeliveries are rejected as STALE by the checkpoint. Do it in batches outside peak hours.

## 6. Retry budgets and tuning

All limits can be set with environment variables (see `.env.example`):

| Stage | Variables (default) | Budget with defaults | When exhausted |
|---|---|---|---|
| Outbox publisher | `OUTBOX_PUBLISHER_MAX_ATTEMPTS` (10), `OUTBOX_PUBLISHER_INITIAL_RETRY_DELAY` (1s), `OUTBOX_PUBLISHER_MAX_RETRY_DELAY` (60s) | About 2 to 4 minutes of broker trouble | Message becomes FAILED (runbook 1) |
| Projection consumer | `PROJECTION_CONSUMER_MAX_ATTEMPTS` (5, range 1–20), `PROJECTION_CONSUMER_INITIAL_BACKOFF` (500ms), `PROJECTION_CONSUMER_MAX_BACKOFF` (8s) | About 7.5 s of database trouble per message (0.5 + 1 + 2 + 4 s waits) | Message goes to the DLQ (runbook 2) |

How the publisher budget is computed: 9 backoff waits with ceilings of 1+2+4+8+16+32+60+60+60 = 243 s. Equal
jitter gives 50 to 100 % of each ceiling, plus confirm timeouts.

Tuning guidance:

- **Raise the publisher budget** (for example `MAX_ATTEMPTS=30`, `MAX_RETRY_DELAY=120s`, about 50 minutes) to
  ride out maintenance windows without manual replays. The cost is a later FAILED signal; alert on
  `northgate.outbox.oldest.unpublished.age` instead.
- **Keep the consumer budget short.** The listener retries in place and holds the message and a consumer
  thread meanwhile. A long budget stalls the queue for every aggregate. The DLQ plus a shovel is cheaper
  than blocking.
- `northgate.outbox.ownership.lost > 0` means leases expire before outcomes are recorded. Check
  `confirm-timeout` and `lease-duration`, and clock synchronization between instances.

## 7. Production implications of prolonged outages

### RabbitMQ unavailable

| Area | Behaviour |
|---|---|
| Commands | Keep working. Events are committed to the outbox in the business transaction, and readiness stays UP. |
| Outbox | Messages stay PENDING and back off. After the publisher budget (about 2–4 minutes by default) they become FAILED. Nothing is lost. |
| Read model | Falls behind. Queries return the last projected state, and `projectedAggregateVersion` stops advancing. The UI shows "processing" for new data. |
| Consumers | Reconnect automatically. Unacknowledged messages are redelivered by the broker (handled by the inbox). |

Recovery:

1. Restore the broker.
2. Replay FAILED messages (runbook 1); new ones publish on their own.
3. Verify that `stalled` is empty.

An outage longer than the budget always needs a manual replay. Size the budget to the expected outage length.

### PostgreSQL unavailable

| Area | Behaviour |
|---|---|
| Commands and queries | Fail with 500. Readiness reports DOWN, so a load balancer stops routing to the instance. Nothing is written, so no events are produced. |
| Publisher | Cannot claim. It logs the error and retries on the next poll. Messages are not consumed from the outbox, so nothing is lost. |
| Consumers | Messages already published fail transiently. After about 7.5 s each one is dead-lettered. During a long outage, everything in flight reaches the DLQ. Later versions of the same aggregates are then staged once the database returns, and reported as stalled. |

Recovery:

1. Restore the database.
2. Move the DLQ back (runbook 2). This also releases the staged versions.
3. Verify that `stalled` is empty.

### Both, or a disk alarm on the broker

- DLQs and queues are durable, with persistent messages and no TTL or length limit, so a long outage grows
  them on disk.
- A RabbitMQ disk or memory alarm makes the broker nack (`REJECTED`), which also counts against the publisher
  budget.
- Monitor the queue depth and broker alarms alongside `northgate.outbox.messages`.

### What is never at risk

The outbox (the source of truth for integration events) is in PostgreSQL, immutable and undeletable. Every
event can always be republished (runbook 1) or replayed into the read model (runbook 4), so outages cost
latency and manual work, not data.
