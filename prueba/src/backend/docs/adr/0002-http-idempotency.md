# ADR 0002 — HTTP idempotency for business commands (Phase 6.20)

- **Status:** Accepted
- **Date:** 2026-12-17
- **Modules:** Platform (owner), Quotation and Policy (consumers)

## Context

The Angular client retries business commands after timeouts and network
failures. Without protection, a retry of "issue policy" or "endorse policy"
could execute twice. Each execution writes business state, immutable audit
records and Transactional Outbox messages in one transaction, so a duplicate
cannot be undone cleanly.

The protection has to keep everything that already holds:

- One atomic transaction per command (business state, audit, Outbox).
- The handlers' declared isolation: Policy uses REPEATABLE_READ; Quotation
  uses the database default, READ_COMMITTED.
- Authorization through `AuthorizationServiceInterface`.
- Module boundaries: Platform depends on nothing but `shared`.

## Decision summary

| Topic | Decision |
|---|---|
| Owner | Platform, public through `platform::api` |
| Header | `Idempotency-Key`, UUID v4, required on 7 endpoints |
| Scope | (authenticated actor, operation, key) |
| Storage | `write_model.idempotency_records` (V21), PostgreSQL only |
| Atomicity | Record claimed and completed inside the business transaction |
| Concurrency | `pg_advisory_xact_lock` per scope + `INSERT … ON CONFLICT DO NOTHING` |
| REPEATABLE_READ | Stale-snapshot claim detected by PostgreSQL (40001) → whole transaction retried from outside, bounded |
| Fingerprint | SHA-256 over canonical JSON (format version 1) |
| Retention | 24 h default; bounded batch cleanup with `SKIP LOCKED` |
| Replay | Stored status, body, `Location`; current authorization checked first |

## Supported operations

| Operation code | Endpoint | Permission | Isolation | Success |
|---|---|---|---|---|
| `CREATE_QUOTE` | `POST /api/quotes` | `QUOTE_CREATE` | DEFAULT (READ_COMMITTED) | 201 + `Location: /api/quotes/{id}` |
| `APPROVE_QUOTE` | `POST /api/quotes/{id}/approve` | `QUOTE_APPROVE` | DEFAULT | 200 |
| `REJECT_QUOTE` | `POST /api/quotes/{id}/reject` | `QUOTE_REJECT` | DEFAULT | 200 |
| `ISSUE_POLICY` | `POST /api/quotes/{id}/issue` | `POLICY_ISSUE` | REPEATABLE_READ | 201 + `Location: /api/policies/{id}` |
| `ENDORSE_POLICY` | `POST /api/policies/{id}/endorsements` | `POLICY_ENDORSE` | REPEATABLE_READ | 201 + `Location: /api/policies/{id}` |
| `CANCEL_POLICY` | `POST /api/policies/{id}/cancel` | `POLICY_CANCEL` | REPEATABLE_READ | 200 |
| `WITHDRAW_CANCELLATION` | `POST /api/policies/{id}/cancellation/withdraw` | `POLICY_WITHDRAW_CANCELLATION` | REPEATABLE_READ | 200 |

Operation codes are persisted and restricted by a CHECK constraint. They must
never change. Adding an operation requires a migration that extends the
constraint.

**Not covered:** GET requests, login, refresh, logout, change password,
administrator bootstrap, `/api/auth/csrf` and actuator endpoints.

## Components

**Public API** (`platform::api`):

- `IdempotencyExecutorInterface.execute(IdempotencyRequest, Supplier<IdempotencyResponse>)`
- `IdempotencyKey` — parses and validates the header value.
- `IdempotencyOperation` — the seven operations and their stable codes.
- `IdempotencyRequest` — key, operation, actor id, isolation, resource ids,
  payload and an authorization callback.
- `IdempotencyResponse` — what the command returns: 2xx status, body DTO,
  approved headers.
- `IdempotencyResult` — what the executor returns: committed or replayed
  status, headers, content type, exact body bytes and the replay flag.
  `toResponseEntity()` builds the HTTP response.

**Internal:**

- `IdempotencyExecutor` (application service) — the protocol below.
- `IdempotencyCleanupService`, `IdempotencyCleanupScheduler` — retention.
- `IdempotencyRepositoryInterface` → `IdempotencyRepositoryAdapter` (JDBC).
- `RequestFingerprintGeneratorInterface` → `RequestFingerprintGenerator`.
- `IdempotencyProperties`; all beans are registered in `PlatformConfiguration`.

**Deviations from the proposed structure:**

- **No JPA entity or Spring Data repository.** The protocol depends on the
  exact statement order (lock, lookup, claim) and on the row count of
  `INSERT … ON CONFLICT DO NOTHING`. Hibernate would flush an entity at an
  arbitrary later point and keep it in the persistence context. The JDBC
  adapter runs on the connection of the surrounding JPA transaction, as
  `UserSecurityLockAdapter` and `PolicyNumberGeneratorAdapter` already do.
- **Extra internal models:** `IdempotencyScope` and `StoredResponse`.
- **Public `IdempotencyResult`:** separates the command's response from the
  committed or replayed outcome.

**Dependencies:**

- Quotation and Policy already declared `platform::api`; their controllers now
  also use `identity::api` `AuthorizationServiceInterface`, which was already
  allowed.
- Identity now declares `platform::api` (its `AuthenticationController` already
  used `EventProcessingContextResolverInterface`; that was the Modulith
  violation). This introduces no cycle.
- Platform still depends only on `shared`.

## HTTP contract

**Request header:** `Idempotency-Key: <UUID v4>`.

- Canonical 8-4-4-4-12 form, version nibble `4`, variant `8`, `9`, `a` or `b`.
- Uppercase hex is accepted and normalized to lowercase.
- Braces, `urn:uuid:` prefixes, missing hyphens and surrounding whitespace are
  rejected. The server never generates a key for the client.

**Responses:**

| Situation | Status | `code` |
|---|---|---|
| First successful execution | original 2xx | — |
| Retry with same key and same request (within retention) | original 2xx, same body, same `Location`, plus `Idempotency-Replayed: true` | — |
| Header missing or blank | 400 | `INVALID_REQUEST` |
| Header not a UUID v4 | 400 | `INVALID_REQUEST` |
| Same key, different request (body, path id) | 409 | `IDEMPOTENCY_CONFLICT` |
| Same key still executing in another request beyond the lock timeout | 503 | `SERVICE_UNAVAILABLE` |
| Bounded claim retries exhausted | 409 | `CONCURRENT_MODIFICATION` |
| Permission revoked since the original execution | 403 | `ACCESS_DENIED` (no replay) |
| Validation, authorization or business failure | unchanged | unchanged (no record stored) |

- All errors use the existing RFC 9457 Problem Details contract.
- No error exposes the stored body, the fingerprint or database details.
- Bean validation of the body runs during argument binding, before the key is
  checked. A request with both an invalid body and a missing key therefore
  reports `VALIDATION_ERROR`.

**Replayed headers:**

- Replayed: `Location` and `Content-Location` (an allow-list enforced by
  `IdempotencyResponse`) and `Content-Type: application/json`.
- Never stored or replayed: `Set-Cookie`, `Authorization`, `X-Correlation-ID`,
  `Date`, and transport or security headers. The current request keeps its own
  correlation id.

**Body:** the response DTO is serialized once with the application
`ObjectMapper`. Those exact bytes are stored and returned, for the original
response and for every replay. A replay never re-reads the aggregate.

**Controller return type:** the endpoints now return `ResponseEntity<byte[]>`
with an explicit `application/json` content type instead of
`ResponseEntity<Dto>`. Status, headers and JSON body are unchanged.

## Request fingerprint (format version 1)

`RequestFingerprintGenerator` hashes, with SHA-256 (lowercase hex), this
canonical JSON:

```json
{"format":1,"operation":"ENDORSE_POLICY","payload":{...},"resources":{"policyId":"..."}}
```

**Inputs:**

- `operation`: the stable operation code.
- `resources`: business-relevant path parameters (`quoteId` or `policyId`).
- `payload`: the validated request DTO.
- No server timestamps, correlation ids, tokens, cookies or other headers. No
  query parameter or header currently affects these commands.

**Canonicalization rules:**

1. Values are converted to a JSON tree by a dedicated Jackson 3 mapper with
   default settings, so application mapper customizations cannot change
   fingerprints. Records serialize by component, enums by name, and
   `LocalDate` as ISO-8601 (`2027-03-01`).
2. Object members are sorted by name (UTF-16 code unit order) at every level.
3. Members whose value is `null` are omitted, so an absent optional field
   equals an explicit `null`. Array order is kept, and so are `null` array
   elements.
4. Numbers are written as plain decimals with trailing zeros stripped:
   `150000`, `150000.00` and `1.5E+5` are equal; `150000.01` differs.
   Non-finite numbers are rejected.
5. Strings are written exactly as received, JSON-escaped: no trimming, case
   folding or Unicode normalization. `"Raise"` and `"Raise "` differ.

**Limitations:**

- **Defaults:** semantically equal requests can still differ. For example,
  `validityDays` absent and `validityDays: 30` differ even when 30 is the
  default.
- **Unicode:** NFC and NFD forms of the same text differ.
- **Format changes:** a new format must increment the version. A record with
  another version is treated as a different request (409) until it expires,
  so deploy format changes with that in mind.
- **Storage:** only the digest is stored. Fingerprints are compared only
  within the same actor, operation and key, never across scopes.

## Persistence (V21)

`write_model.idempotency_records`:

| Column | Notes |
|---|---|
| `record_id` UUID PK | |
| `actor_id` UUID | No foreign key, so Platform stays independent of Identity and User |
| `operation` VARCHAR(50) | CHECK on the seven codes |
| `idempotency_key` UUID | CHECK version 4 and RFC variant |
| `request_fingerprint` VARCHAR(64) | CHECK `^[a-f0-9]{64}$` |
| `fingerprint_version` SMALLINT | ≥ 1 |
| `response_status` SMALLINT | 200–299 |
| `response_content_type`, `response_headers` JSONB object, `response_body` TEXT | |
| `created_at`, `completed_at`, `expires_at` TIMESTAMPTZ | UTC; `expires_at > created_at` |

**Constraints:**

- `uq_idempotency_records_scope UNIQUE (actor_id, operation, idempotency_key)`
  is the authoritative uniqueness check.
- `idx_idempotency_records_expires_at` supports cleanup.
- `ck_idempotency_records_completion`: a row is either a claim (no response
  columns) or complete (status, headers, `completed_at`, body together with
  content type).

**Triggers:**

- `trg_protect_idempotency_record` (BEFORE UPDATE):
  - Completed rows are immutable.
  - A claim may only be completed; scope, fingerprint and lifetime never
    change.
  - Expired rows are removed with DELETE, never overwritten.
- `trg_require_completed_idempotency_record` (DEFERRABLE INITIALLY DEFERRED
  constraint trigger): a transaction cannot commit an uncompleted claim. An
  in-progress row is therefore never visible to anyone and cannot be left
  behind by a crash.

**Never stored:** request payloads, access or refresh tokens, passwords or
password hashes, `Authorization` headers or cookies.

## Transaction isolation strategy

The executor owns the transaction (`TransactionTemplate`) and starts it with
the isolation in `IdempotencyRequest`. The handler's `@Transactional`
(`REQUIRED`) joins that transaction.

Spring does not validate isolation when a method joins an existing
transaction (`validateExistingTransaction` is false). A mismatch would
silently downgrade the handler, so:

- Each controller declares a single `COMMAND_ISOLATION` constant:
  - `QuoteCommandController`: `DEFAULT`, the same as the quote handlers'
    `jakarta.transaction.Transactional`. Behavior is unchanged: the database
    default, READ_COMMITTED.
  - `PolicyIssuanceController` and `PolicyCommandController`:
    `REPEATABLE_READ`, the same as the four policy handlers.
- `IdempotentCommandIsolationTest` reads each handler's transaction attribute
  through `AnnotationTransactionAttributeSource` and fails if it differs from
  the controller constant.
- The executor refuses to run inside an existing transaction
  (`IllegalStateException`). Otherwise the isolation could not be applied, and
  a retry could not start a fresh transaction.
- No `REQUIRES_NEW`: the record and the business changes are never committed
  independently.

The global `validateExistingTransaction` flag was considered and rejected. It
would change behavior for every existing transaction in the application,
including Identity paths that this phase does not verify.

## Concurrency and locking protocol

One attempt is one transaction at the command's isolation:

1. `SELECT pg_advisory_xact_lock(0x49444D50, k)`:
   - `k` is the first 32 bits of SHA-256(`actor|operation|key`).
   - The wait is bounded: `lock_timeout` is set transaction-locally for this
     statement only, then restored.
   - The lock serializes executions of the same scope across all instances.
     It needs no row and is released at commit or rollback, including when
     the process dies.
2. Authorization callback: current permission check.
3. Timestamp (`Clock`, truncated to microseconds), taken after the lock.
4. `SELECT` the completed record of the scope.
5. Unexpired record (`now < expires_at`):
   - Same fingerprint: return the stored response (replay). The command is not
     invoked, so there is no business change, audit record or Outbox message.
   - Different fingerprint: `IDEMPOTENCY_CONFLICT`; the transaction rolls
     back.
6. Otherwise claim:
   - If the record found is expired: `DELETE` it (only where
     `expires_at <= now`).
   - `INSERT … ON CONFLICT (actor_id, operation, idempotency_key) DO NOTHING`.
7. Run the command (the handler joins the transaction).
8. Serialize the response. A failure here throws, which rolls back the command.
9. `UPDATE` the claim with the response; the trigger allows exactly this
   transition.
10. Commit. `execute` returns only after a successful commit.

**Why the lookup is reliable:**

- **READ_COMMITTED:** every statement after the lock sees all data the
  previous lock holder committed. The lookup in step 4 is authoritative.
- **REPEATABLE_READ:** PostgreSQL freezes the snapshot at the transaction's
  first query, which is the lock statement itself, *before* it waits.
  Acquiring the lock does not refresh the snapshot, so a record committed by
  the previous holder can be invisible in step 4. The claim in step 6 detects
  this: an `ON CONFLICT` insert, or a `DELETE`, that meets a row committed
  after the snapshot raises `40001 serialization_failure`.
  - The adapter converts only 40001 and 40P01 from the claim statements, and a
    0-row insert, into `IdempotencyClaimConflictException`. It never issues
    another statement in the aborted transaction.
  - `TransactionTemplate` rolls back, and the executor retries the *whole*
    attempt from outside the transaction.
  - The new transaction's snapshot is taken after the previous holder
    committed, so the lookup now finds the record and replays it or reports
    the conflict.
- **Retries are bounded:** `retry.max-attempts`, default 3, with a linear
  backoff of `retry.backoff × attempt`. They keep the same key and
  fingerprint. Business exceptions and 40001 errors raised by the business
  logic itself are *not* retried; they keep their existing mapping (409
  `CONCURRENT_MODIFICATION`). Exhausted retries also return 409
  `CONCURRENT_MODIFICATION`.
- **No double execution:** a retry runs only after the previous attempt rolled
  back, so it leaves no business change, audit record, Outbox message or
  idempotency record. The commands have no external side effects (the Outbox
  publishes asynchronously), so nothing can be executed twice outside the
  database.

**Concurrent requests with the same scope:**

| Situation | Outcome |
|---|---|
| Identical requests | The first holder executes and commits; the second waits, then replays (RC directly; RR after one retry) |
| Different fingerprints | One executes; the other waits, then gets 409 `IDEMPOTENCY_CONFLICT` |
| First holder rolls back | Its claim disappears; the waiter claims and executes |
| Waiter exceeds `lock-timeout` | 503 `SERVICE_UNAVAILABLE` (55P03), transaction aborted, nothing written; retrying with the same key is safe |

**REPEATABLE_READ guarantees are preserved:**

- Policy commands still run entirely in one REPEATABLE_READ transaction.
- The snapshot is now taken at the lock statement, a few statements earlier
  than before. For uncontended keys the difference is negligible.
- Concurrent changes to the same policy by other requests still raise
  serialization failures and still map to 409, exactly as before.
- Under REPEATABLE_READ, the authorization check reads the snapshot taken at
  the start of the attempt.

## Retention and cleanup

**Expiration:**

- `expires_at = created_at + retention`, where `created_at` is the claim time
  after the lock.
- A record protects its scope while `now < expires_at`. From `expires_at` on
  it is ignored and replaced by the next execution with that key (delete +
  insert in the same transaction).
- After expiration replay protection is not guaranteed. The domain invariants
  still apply, for example a quote cannot be issued twice.

**Cleanup** (`IdempotencyCleanupService`, scheduled by
`IdempotencyCleanupScheduler` through Spring's built-in `@EnableScheduling`
infrastructure):

- Each batch is a short READ_COMMITTED transaction:

  ```sql
  DELETE … WHERE record_id IN (
      SELECT record_id … WHERE expires_at <= :now
      ORDER BY expires_at LIMIT :batch FOR UPDATE SKIP LOCKED)
  ```

- Indexed and bounded, with at most 20 batches per run. Instances never wait
  on each other or on a request that is replacing an expired row.
- Only expired rows are deleted, so cleanup can never re-open a key within
  its retention period.
- An expired row deleted concurrently is handled like any other claim
  conflict: a 0-row delete under RC, or a 40001 retry under RR.

**Configuration:**

```yaml
northgate:
  platform:
    idempotency:
      retention: 24h        # 1m .. 30d
      lock-timeout: 5s      # 100ms .. 60s
      retry:
        max-attempts: 3     # 1 .. 10
        backoff: 25ms       # 0 .. 1s
      cleanup:
        enabled: true       # per instance
        interval: 15m       # 10s .. 24h (also the initial delay)
        batch-size: 500     # 1 .. 10000
```

Instances must keep synchronized clocks (NTP), as ADR 0001 already requires.
Skew shifts expiration and cleanup by the skew.

## Security considerations

- **Authentication first:** Spring Security authenticates the request before
  the controller runs. The actor comes from the validated security context
  (`CurrentActorProviderInterface`), never from the body or a header.
- **Scope:**
  - Keys are scoped per actor: one user cannot replay, probe or block another
    user's keys.
  - The lock key includes the actor, so contention is confined to the actor's
    own keys.
- **Authorization:** the current permission is checked inside the transaction
  before every execution *and* every replay. A user whose role was revoked
  receives 403 and never the stored response. Handlers still perform their own
  check, unchanged.
- **Sensitive data:** no sensitive authentication data is stored. Stored
  responses contain only business DTOs that were already returned to the same
  actor.
- **Errors and logs:**
  - Error messages never echo the key, the fingerprint or the stored body.
  - Logs record the operation code only, never the key or the fingerprint.
- **Lock timeout:** bounded, so a long-running duplicate cannot hold a
  request thread indefinitely.

## Angular integration expectations (not implemented in this phase)

- Generate one UUID v4 (`crypto.randomUUID()`) per *intended* business
  operation, when the user submits.
- Send it as `Idempotency-Key` on that POST and reuse the **same** key for
  every retry of the same operation: timeouts, network errors, 503
  `SERVICE_UNAVAILABLE`, or 409 `CONCURRENT_MODIFICATION` caused by exhausted
  retries.
- Generate a **new** key for a new intentional operation, including after the
  user edits the form, and after a 4xx business or validation error that the
  user corrects.
- 409 `IDEMPOTENCY_CONFLICT` means the key was reused for a different request.
  This is a client bug: do not retry with that key.
- `Idempotency-Replayed: true` marks a replay; treat it exactly like the
  original success.
- Keep the key only as long as the operation is pending. Retries after the
  retention period (24 h) are not protected.

## Known limitations and technical debt

- **Lock-key collisions:** the 32-bit key can collide across scopes. That only
  serializes unrelated requests; correctness is unaffected.
- **Stale snapshot retries:** under REPEATABLE_READ, a contended duplicate
  always needs one retry.
- **Isolation duplication:** each controller's isolation repeats the handler's
  annotation. A test guards it, but it is still declared twice.
- **Validation order:** body validation runs before key validation.
- **Fingerprint limits:** see the canonicalization limitations above.
- **No metrics yet:** there are no counters for replays, conflicts, lock
  timeouts or cleanup.
- **Comprehensive automated tests** (concurrency, retention, replay
  authorization) remain scheduled for the final QA phase.
