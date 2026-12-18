# Northgate Cover backend: final report

> **Snapshot of the backend phase (2026-12-17).** Later work (simple backend, sync, simulations, endorsement withdrawal, market administration, new screens) is not listed here. For the current state, see the [root README](../../../../README.md) and [docs/ARCHITECTURE.md](../../../../docs/ARCHITECTURE.md).

- **Date:** 2026-12-17 (updated after developer review of the architectural decisions)
- **Scope:** Phases 6.21 (outbox publication), 6.23 (query API), 6.24 (OpenAPI), 6.25 (tests), 6.26 (docs),
  6.27 (frontend handoff), 6.28 (quality review)
- **State:** **ready for Angular integration.** Nothing was committed, pushed or deployed.

## 1. Executive summary

The backend runs the complete CQRS loop:

1. A REST command updates the aggregate and appends audit and outbox records in one transaction.
2. A fenced, lease-based publisher sends the events to RabbitMQ with publisher confirms and mandatory returns.
3. Idempotent, order-tolerant listeners project them into the read model.
4. A paginated, authorized query API serves the read model.

Every failure path ends in a visible place: a `FAILED` outbox row or a DLQ message. Administrators recover
both with audited, least-privilege tools. Nothing is silently dropped or deleted.

The four architectural decisions were **approved** by the developer on 2026-12-17 (§4). Their follow-up
requirements are implemented and tested:

- retired audit-only events can never be replayed;
- replay audits are complete;
- retry limits are configurable;
- the DLQ recovery procedure is executable and executed by a test;
- the ACTIVE filter behaves correctly at the effective-date boundary.

The final verification passed:

- 259 tests, 0 failed, 0 skipped, run twice;
- the boot jar started from scratch on an empty PostgreSQL, applied all 23 migrations, and reported ready
  without RabbitMQ.

## 2. Final verification (executed 2026-12-17)

### Build commands

Run from `backend/`, with Docker through Colima:

| Command | Result |
|---|---|
| `./gradlew clean compileJava` | ✅ BUILD SUCCESSFUL |
| `./gradlew test` | ✅ **259 run, 259 passed, 0 failed, 0 skipped** |
| `./gradlew check --rerun-tasks` | ✅ BUILD SUCCESSFUL, second full run: **259/259, 0 skipped**. `check` = `test` only; no static analysis plugin is configured. |
| `./gradlew bootJar` | ✅ `build/libs/insurance-0.0.1-SNAPSHOT.jar` (86 MB) |
| `./gradlew exportOpenApi` | ✅ 2/2; `docs/api/openapi.{json,yaml}` regenerated (includes `replayable` and `OUTBOX_MESSAGE_NOT_REPLAYABLE`) |

**No silently skipped tests.** The build fails when any test is skipped (`build.gradle.kts`). The JUnit XML
reports of both runs sum to 259 tests and 0 skipped, across 55 files.

### Coverage by verification area

| Area | Evidence (all passing in both runs) |
|---|---|
| Compilation | `clean compileJava` |
| Spring Modulith | `ModularArchitectureTest` (module dependency verification) |
| ArchUnit | `HexagonalArchitectureTest`, `UserStatusOrchestrationArchitectureTest` (4), `ProjectionArchitectureTest` (7) |
| Flyway migrations | `IntegrationEventSchemaV2MigrationTest` (3; V23 on existing data), `ReadModelMigrationTest` (8); **jar smoke test:** 23 migrations applied to an empty database, now at v23 |
| Application startup | `InsuranceApplicationTests` (2), `Rating Configuration Integration` (4); **jar smoke test:** started in 3.8 s, 0 ERROR log lines |
| Swagger UI | `OpenApiDocumentationTest` (2); **jar smoke test:** `/swagger-ui.html` → 302, `/swagger-ui/index.html` → 200 |
| OpenAPI JSON and YAML | `OpenApiDocumentationTest`; **jar smoke test:** `/v3/api-docs` 200 (title "Northgate Cover API", 1.0.0, 23 paths), `/v3/api-docs.yaml` 200; disabled by default (`QueryAndOperationsApiTest`) |
| Authentication and authorization | `AuthenticationFlowTest` (3), `QueryAndOperationsApiTest` (permission matrix), `IdempotentCommandIsolationTest`; **jar smoke test:** business endpoints → 401, login without CSRF → 403, `/actuator/env` not exposed (401) |
| Outbox publication | `OutboxPublicationIntegrationTest` (4), `OutboxPublisherServiceTest` (7), `RetryBackoffPolicyTest`, `PublicationResultTest` |
| RabbitMQ consumers | `ProjectionDeliveryEndToEndTest` (4: out-of-order, duplicates, legacy schema, DLQ, DLQ recovery), `IntegrationEventEnvelopeReaderTest` |
| Query APIs | `QueryAndOperationsApiTest` (4), `PolicyLifecycleEndToEndTest` (2), `PolicyProjectionProcessorTest` (16, including the ACTIVE boundary), `QuoteProjectionProcessorTest` |
| Administrative operations | `QueryAndOperationsApiTest`, `OutboxPublicationIntegrationTest`, `ProjectionDeliveryEndToEndTest` (checkpoints, stalled) |
| Replay authorization | `OutboxPublicationIntegrationTest` (AGENT → 403; blank reason → 400; ADMIN → 200 with full audit; repeat → 409; retired → 409 `OUTBOX_MESSAGE_NOT_REPLAYABLE`), `OutboxReplayPolicyTest` (4) |
| Projection rebuild safety | `QueryAndOperationsApiTest` (rebuild is ADMIN-only, needs a reason, and repopulates queries). The service writes a `READ_MODEL_REBUILD_REQUESTED` audit record; no test asserts that record yet. `ProjectionRebuildService` runs one rebuild per instance (409 `CONCURRENT_MODIFICATION`). The outbox cannot be deleted, so history is never lost. |
| Readiness independent of RabbitMQ | **Jar smoke test:** RabbitMQ pointed at a closed port; readiness and liveness `{"status":"UP"}` |

**Jar smoke test method.** The real `bootJar` artifact ran against a throwaway `postgres:17-alpine` container
on a random port, with generated keys and a random password. The container and process were removed
afterwards. The developer's `northgate-postgres` and `northgate-rabbitmq` were not touched. The script is in
the session scratchpad and is not part of the repository.

**Potential intermittent CI issue.** In one earlier full-suite run,
`ProjectionDeliveryEndToEndTest#unsupportedSchemaAndMalformedMessagesAreDeadLetteredNotDropped` timed out once
after 20 s, waiting for a dead letter. The helper was made order-independent. Every full run since passed,
including both final runs. **The root cause has not been proven.** Watch this test in CI, and keep the
JUnit XML if it recurs.

### Test inventory

| Tests | Count |
|---|---|
| Baseline at session start | 196 run, 21 failing (shared Hikari pool); context tests excluded because they used the developer database |
| Pre-existing tests (all passing, context tests isolated) | 201 |
| Added in the first round | 51 |
| Added after the developer review | 7: `OutboxReplayPolicyTest` 4, `OutboxPublicationIntegrationTest#retiredAuditOnlyEvents…` 1, `ProjectionDeliveryEndToEndTest#deadLetteredMessagesAreRecovered…` 1, `PolicyProjectionProcessorTest#activeFilterKeepsAScheduledCancellation…` 1 |
| **Total** | **259** |

Scenario coverage A–H and the additions: `docs/testing.md`.

## 3. What was delivered

| Phase | Delivered |
|---|---|
| Event contract | Envelope schema 2 (`versionEventCount`) and gap-free sequencing. Fixes for `QuoteRejected` and `QUOTE`. User and identity events are audit-only. `V23__integration_event_schema_v2.sql`. |
| 6.21 Outbox | `OutboxPublisherService`, `RabbitMQIntegrationEventPublisher`, fenced repository (`SKIP LOCKED`, lease, claim token), jittered backoff, scheduler, Micrometer metrics, audited replay with `OutboxReplayPolicy`. |
| Consumers | `ProjectionMessageListener`, strict envelope reader, transient-failure classifier, bounded and configurable in-place retry → DLQ, bounded checkpoint lock waits. |
| 6.23 Query API | `GET /api/quotes`, `/api/quotes/{id}`, `/api/policies`, `/api/policies/{id}`, `/api/policies/{id}/movements`. Filters, exact totals, stable sort, configurable max page size, `projectedAggregateVersion`. |
| Operations | `operations` module: outbox status, failed list (with `replayable`), replay, stalled aggregates, checkpoints, rebuild (ADMIN only). |
| 6.24 OpenAPI | springdoc 3.3.0, `OpenApiConfiguration`, off by default, GET-only documentation matchers, exports in `docs/api/`, `exportOpenApi` task. |
| 6.25 Tests | Isolated Testcontainers infrastructure, skipped-test guard, 58 new tests. |
| 6.26 Docs | ADR 0004 (approved decisions recorded), event contracts, AsyncAPI, runbooks 0–7, `testing.md`, `.env.example`, `.gitignore`. |
| 6.27 Handoff | `frontend-handoff.md`, single comprehensive document (§6). |
| 6.28 Review | Defects fixed (below), readiness independent of RabbitMQ, this report, `ai-usage.md`. |

### Changes made after the developer review

| Requirement | Change |
|---|---|
| Retired `user.*` events must not be replayable | New `OutboxReplayPolicy`. It rejects routing keys `user.*` and `identity.*`, and any row whose `last_error` starts with `RETIRED_ROUTE`, with 409 **`OUTBOX_MESSAGE_NOT_REPLAYABLE`**. This is a new error code, needed to distinguish the case from `OUTBOX_MESSAGE_NOT_FAILED`. The row stays FAILED and unchanged, and no audit record is written. `OutboxMessageSummary.replayable` lets the UI hide the button. Eligibility is checked under the same row lock as the replay (`lockFailed`). |
| Replay audit completeness | Already recorded: actor, reason, timestamp, previous attempts and previous error, plus the event type, routing key, aggregate and correlation id. The test now asserts every field, the preserved `eventId` and the unchanged payload. |
| Configurable retry limits | `OUTBOX_PUBLISHER_MAX_ATTEMPTS`, `…_INITIAL_RETRY_DELAY`, `…_MAX_RETRY_DELAY`, `PROJECTION_CONSUMER_MAX_ATTEMPTS` (validated 1–20), `…_INITIAL_BACKOFF`, `…_MAX_BACKOFF`, in `application.yml` and `.env.example`. |
| Executable DLQ recovery | Runbook 2 relied on the UI's *Move messages*, which needs the shovel plugins; the compose broker does not enable them. It now gives exact `rabbitmq-plugins` and `rabbitmqctl set_parameter shovel` commands, which a new test executes on the RabbitMQ 4.2 container. |
| Outage implications | Runbook 6 (budgets and tuning) and runbook 7 (prolonged RabbitMQ, PostgreSQL or disk-alarm outages). Its claims were checked against the code: generic 500 on a database outage, the scheduler catching and retrying, queues without TTL or length limit. |
| ACTIVE boundary | The SQL was already correct. A new test follows one policy from the day before its effective cancellation date (ACTIVE, shown as `CANCELLATION_SCHEDULED`) to the date itself (not ACTIVE; `CANCELLED`). |

### Defects found and fixed (whole engagement)

| # | Defect | Impact | Fix |
|---|---|---|---|
| 1 | `QuoteRejected.eventType()` = `"QuoteCreated"` | Consumers keyed on type misread rejections | Schema 2 emits `QuoteRejected`; schema-1 alias kept |
| 2 | Hikari durations `5s` / `30m` (introduced earlier in this session) | Application could not start | Milliseconds |
| 3 | CSRF matcher used `getServletPath()` | Protection depended on servlet mapping | `PathPatternRequestMatcher` |
| 4 | Publisher could re-claim a message inside one cycle | Outage burned all attempts in seconds | Claims bounded by cycle start |
| 5 | Lock timeout 55P03 not transient | Messages dead-lettered on a lock wait | SQLSTATE classification |
| 6 | Test pool closed by one context | 21 false failures | `DelegatingDataSource` |
| 7 | Context tests used the developer database and keys | Risk to developer data | Isolated Testcontainers |
| 8 | `CsrfToken` documented as a query parameter | Misleading contract | Hidden from OpenAPI |
| 9 | Retired `user.*` rows replayable through the generic endpoint | Historical audit-only events could be published | `OutboxReplayPolicy` |
| 10 | DLQ runbook not executable on the compose broker | Recovery blocked during an incident | Exact commands, verified by a test |
| 11 | Handoff claimed locked logins return 403 | Wrong UI branch | Corrected: generic 401 `AUTHENTICATION_FAILED` (anti-enumeration) |

## 4. Approved architectural decisions (developer, 2026-12-17)

| # | Decision | Approval conditions | Status |
|---|---|---|---|
| 1 | User and identity events are audit-only (no legitimate integration consumers) | Preserve historical outbox records. Retired `user.*` events must not be replayable through the generic endpoint. | ✅ Implemented and tested (§3) |
| 2 | Manual replay resets publication attempts to 0 | Preserve the original `eventId` and immutable content. Audit the actor, reason, timestamp and previous failure. | ✅ Tested |
| 3 | 5 bounded consumer retries, then dead-letter routing | Configurable limits. Executable, documented DLQ recovery. Production implications of prolonged outages documented. | ✅ Environment variables, runbooks 2, 6 and 7, executed test |
| 4 | `status=ACTIVE` includes scheduled cancellations while coverage continues | Exclude from the effective cancellation date on | ✅ Boundary test |

The decisions are recorded as **[Approved 2026-12-17]** in ADR 0004.

## 5. Git security review

| Check | Result |
|---|---|
| `cookies.txt` | Unstaged with `git rm --cached -- cookies.txt`; the file remains on disk (204 bytes) and **was not read**. `git check-ignore` confirms it is ignored (`.gitignore:50`); `git status` no longer lists it. |
| Key, env and cookie files on disk (outside build output) | `.env` (ignored; holds `JWT_SECRET`), `cookies.txt` (ignored). Only `.env.example` is tracked. |
| Staged file names (316 staged entries plus untracked files) | Pattern search for `.env`, `.pem`, `.key`, `.p12`, `.jks`, `.pfx`, `id_rsa`, secret, credential, token, password, cookie. Only **source code and migrations** match by name (for example `RefreshTokenHasher.java`, `V17__create_refresh_token_history.sql`); no secret material. |
| Staged configuration values (classified, values never printed) | `.env.example`: `DB_PASSWORD` is a placeholder; `ADMIN_BOOTSTRAP_PASSWORD` and `RABBITMQ_PASSWORD` are empty. `docker-compose.yml`: both passwords use `${VAR:?…}` (required, no default). `application.yml`: every password is `${ENV}` without a default. |
| Suspicious filenames to report | **None** besides `cookies.txt`, which is now handled. |

Nothing was committed or pushed. The only index change was the approved `git rm --cached`.

## 6. Frontend handoff

`docs/frontend-handoff.md` is the single document for the Angular team. Every statement in it was checked
against the code, and the DTO tables are generated from the OpenAPI export. It contains:

- the complete endpoint inventory with the exact permission per endpoint;
- request and response DTOs;
- the authentication, refresh-token and CSRF flow;
- idempotency rules and the error-code table (after sanitization);
- pagination, filters and sort orders;
- quote, policy and cancellation statuses, and premium movement types;
- currency and date formats, and projection synchronization;
- administrative operations;
- Swagger URLs, OpenAPI export commands, and TypeScript generation (not executed);
- the capability matrix for ADMIN, AGENT and RISK_ANALYST;
- a dashboard matrix separating supported widgets from those that need new backend functionality.

## 7. Migration inventory

| Version | File | Git state | Notes |
|---|---|---|---|
| V1–V15 | schemas, users, identity, admin protection, audit, outbox, immutability, market, quotes, ledger, policies, versions, cancellations, FKs, aggregate integrity | committed (`HEAD`) | Unchanged |
| V16 | `create_authentication_sessions` | staged | Identity sessions (pre-existing developer work) |
| V17 | `create_refresh_token_history` | staged | " |
| V18 | `enforce_session_integrity` | staged | " |
| V19 | `create_refresh_token_hash_registry` | staged | " |
| V20 | `require_fresh_refresh_token_hash` | staged | " |
| V21 | `create_idempotency_records` | staged | HTTP idempotency (ADR 0002) |
| V22 | `create_read_model` | staged | CQRS read model (ADR 0003) |
| V23 | `integration_event_schema_v2` | staged | This engagement (ADR 0004): `version_event_count`, checks, immutability extension, delete protection, retirement of pending `user.*` rows, staged-event count |

- No applied migration was modified. The next free version is **V24**.
- All 23 migrations apply cleanly to an empty database (jar smoke test). V23 also applies to a database with
  existing V22 data (`IntegrationEventSchemaV2MigrationTest`).
- **Before deploying V23 anywhere with real data:** it marks pending `user.*` outbox rows as FAILED with
  `RETIRED_ROUTE`. This was approved (decision 1).

## 8. Suggested commit sequence (not executed)

Run in this order from the repository root. Review each `git add` set; V16–V22 and the identity work are
already staged by the developer. Each message ends with the
`Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` trailer.

```text
fix(config): bind Hikari timeouts in milliseconds
feat(messaging)!: integration event schema v2 with versionEventCount (V23)
  BREAKING CHANGE: quote events use aggregateType QUOTE and QuoteRejected; user events are audit-only
feat(platform): publish outbox with RabbitMQ confirms, fenced leases, backoff and audited replay
feat(platform): reject replay of audit-only and retired outbox messages
feat(projection): consume integration events with DLQ and bounded checkpoint locks
feat(config): make publisher and consumer retry budgets configurable
feat(projection): add read-only query API for quotes and policies
feat(operations): add administrator endpoints for outbox and projection recovery
fix(security): match CSRF-protected endpoints by path pattern
feat(api): document the API with OpenAPI 3 and Swagger UI (disabled by default)
test: isolate context tests with Testcontainers and add scenarios A-H
test: verify DLQ shovel recovery and the ACTIVE cancellation boundary
docs: add ADR 0004, event contracts, runbooks, frontend handoff and final report
chore: update .env.example and ignore local cookie captures
```

## 9. Roadmap

| Priority | Item | Why |
|---|---|---|
| High | CI pipeline running `./gradlew check` with Docker | Keep the 0-skipped guarantee; watch the DLQ test |
| High | Inbox retention job for `read_model.processed_events` | Unbounded growth (runbook 5) |
| High | Outbox archive strategy plus rebuild from archive | The outbox grows forever, and rebuild depends on it |
| High | Production retry budgets (runbook 6) | Defaults tolerate about 2–4 minutes of broker outage |
| Medium | Static analysis (Checkstyle, SpotBugs, Error Prone) and coverage (JaCoCo) in `check` | `check` is tests only |
| Medium | Asynchronous rebuild with progress, and a distributed lock across instances | Today synchronous, one per instance |
| Medium | Audited DLQ replay endpoint | Today an operator shovel procedure (runbook 2) |
| Medium | Dashboard APIs: aggregation, date ranges, creator filter, sort parameters | Frontend handoff §12 |
| Medium | Keyset pagination and trigram search | Deep offsets; prefix-only search |
| Medium | Multi-instance publisher test (two JVMs) | Concurrency covered by SQL design, not by a test |
| Low | Rate limiting on login and refresh | Lockout exists; rate limiting adds defence in depth |
| Low | User-management and audit-query APIs | Permissions exist without endpoints |
| Low | `application.properties` `spring.application.name=insurance` overrides the YAML name | Cosmetic, left untouched |

## 10. Traceability matrix: pending developer verification

> **Status: PENDING DEVELOPER VERIFICATION.** The assessment, RFC and specification are not in the
> repository. The requirement titles below are **inferred** from the code, ADRs and the prompt, and must be
> mapped to the original R01–R07 / NFR01–NFR02 text by the developer. No external spreadsheet was updated.

| ID (inferred) | Requirement | Implementation | Evidence (tests) |
|---|---|---|---|
| R01 | Quote a small business: rating by business type, minimum premium, risk loading, validity window | `rating`, `quotation`; `POST /api/quotes` | `RatingServiceTest`, `MarketConfigurationTest`, `PolicyLifecycleEndToEndTest` (340.00, 792.00) |
| R02 | Manual review above a threshold; approve or reject by an analyst | `QuoteReviewService`, approve and reject endpoints | `PolicyLifecycleEndToEndTest#highValueQuote…` |
| R03 | Issue a policy from a valid quote, once | `IssuePolicyCommandHandler`; `POST /api/quotes/{id}/issue` | `PolicyLifecycleEndToEndTest` (409 `POLICY_ALREADY_EXISTS`), `QueryAndOperationsApiTest` |
| R04 | Endorse insured value with prorated premium and immutable versions | `Policy.endorse`, ledger | `PolicyTest$Endorsement`, `PolicyLifecycleEndToEndTest` |
| R05 | Schedule and withdraw cancellations with refunds and reversals | `Policy.cancel/withdraw`, ledger | `PolicyTest$Cancellation/$Withdrawal`, `PolicyLifecycleEndToEndTest` |
| R06 | Immutable premium ledger and audit trail | `ledger`, audit log, immutability triggers | `PolicyLifecycleEndToEndTest` (4 movements, net premium), `OutboxPublicationIntegrationTest` (immutability, replay audit) |
| R07 | Search and view quotes and policies | Query API (6.23) over the CQRS read model | `QueryAndOperationsApiTest`, `PolicyProjectionProcessorTest` (including the ACTIVE boundary), `ProjectionDeliveryEndToEndTest` |
| NFR01 | Security: authentication, authorization, session safety, no secret leakage | JWT, HttpOnly refresh rotation with reuse detection, CSRF, RBAC, sanitized Problem Details | `AuthenticationFlowTest`, `QueryAndOperationsApiTest#endpointsRequire…`, `OpenApiDocumentationTest`, jar smoke test |
| NFR02 | Reliability and consistency: idempotency, at-least-once delivery, recovery | HTTP idempotency (ADR 0002), outbox plus confirms, inbox, DLQ, guarded replay, rebuild | `IdempotentCommandConcurrencyTest`, `OutboxPublicationIntegrationTest`, `ProjectionDeliveryEndToEndTest`, `IdempotentCommandIsolationTest` |

## 11. Interview preparation

**Why a transactional outbox?**
Writing the aggregate and publishing to RabbitMQ cannot be atomic without two-phase commit. The outbox makes
the event part of the business transaction. A separate publisher delivers it at least once, so the broker's
availability never blocks commands.

**How do you avoid two publishers sending the same row, and stale updates?**
`FOR UPDATE SKIP LOCKED` lets each instance claim different rows. Each claim gets a lease and a random claim
token. Every later transition re-locks the row and checks the token and the lease. A publisher whose lease
expired cannot mark a row someone else now owns, and this is counted in a metric.

**When is a message "published"?**
Only after a positive publisher confirm **and** no mandatory return. An ack with a return means unroutable, so
it is retried, not marked as published. Timeouts are treated as "possibly delivered", which is why consumers
deduplicate.

**How does the consumer handle duplicates and ordering?**
Three layers:

- An inbox keyed by `eventId` stops duplicates.
- A per-aggregate checkpoint row locked with `SELECT FOR UPDATE` serializes the versions of one aggregate.
- Early versions are staged and applied when the gap closes.

The broker's ordering is never assumed.

**Why `versionEventCount`?**
One command can produce several events (policy lifecycle plus ledger movements). Without the count, the
consumer needs a hard-coded list of the events each command emits. With it, completeness is self-describing.
It is computed after mapping, so audit-only events do not create gaps.

**What happens when RabbitMQ is down?**
Commands still succeed and readiness stays UP. Messages back off with jitter. After the attempt budget they
become FAILED, are visible to administrators and are replayed with an audit record. Nothing is deleted.

**Why a new `operations` module?**
Administrator endpoints need `identity` for authorization. `identity` already depends on `platform::api`, so
putting them in `platform` would create a cycle. The new module only orchestrates and owns no data.

**How do the frontend and the eventually consistent reads work together?**
Commands return `aggregateVersion`, and queries expose `projectedAggregateVersion`. The UI polls with backoff
until it catches up, and a 404 right after creation means "not projected yet".

**How is HTTP idempotency implemented?**
A transaction-scoped advisory lock on (actor, operation, key) and a request fingerprint. The stored response is
replayed byte for byte with `Idempotency-Replayed: true`. Authorization is re-checked before every replay
(ADR 0002). The concurrent test sends 8 parallel requests and verifies one execution plus 7 replays.

**Why no CORS?**
The SPA is served same-origin, through the dev proxy locally and the reverse proxy in deployment. This keeps
`SameSite=Strict` cookies working and avoids an attack surface.

**How do you know the tests protect you?**
All infrastructure tests use Testcontainers and the build fails on any skipped test. The end-to-end tests drive
the real HTTP, RabbitMQ and PostgreSQL path. Several real defects were caught this way (Hikari binding, CSRF
matcher, publisher cycle).

**Why can't an administrator replay a retired user event?**
User and identity events are audit-only: no consumer and no binding exists for them. Replaying one would at
best fail again as UNROUTABLE. At worst, after a future binding, it would deliver years-old history to a
consumer that never agreed to it. The guard checks both the routing-key prefix and the `RETIRED_ROUTE` marker,
under the same row lock as the replay. Lifting it is a deliberate code change.

## 12. Remaining risks and limitations

| Risk | Mitigation or next step |
|---|---|
| Intermittent DLQ test timeout (seen once; root cause **not proven**) | Watch it in CI; keep the JUnit XML if it recurs |
| Traceability is inferred | Developer maps it to the original assessment (§10) |
| Default publisher budget (about 2–4 minutes) shorter than typical maintenance windows | Tune with the environment variables (runbook 6) |
| Long database outage dead-letters in-flight messages (about 7.5 s budget per message) | Approved; recovery with runbook 2 (tested) |
| Rebuild is synchronous, per instance, and complete only while outbox rows are retained | Roadmap: asynchronous rebuild, outbox archive |
| No inbox retention job, no outbox archive | Roadmap |
| Offset pagination; prefix-only search; no aggregation APIs for dashboards | Roadmap; handoff §12 |
| `check` has no static analysis or coverage gates | Roadmap |
| Not verified: Angular client, browsers, multi-instance publishing, load, AWS, the developer's own environments | Out of scope or deliberately untouched |

## 13. Readiness for Angular integration

**Ready.**

- The REST contract is complete for the quote, review, issue, endorse, cancel and withdraw lifecycle, with
  queries and administrator operations.
- It is documented (OpenAPI plus `frontend-handoff.md`) and exported for client generation.
- It is verified end to end over HTTP, RabbitMQ and PostgreSQL.
- The Angular team should start from the handoff:
  - same-origin proxy;
  - CSRF and in-memory token interceptor;
  - idempotency keys;
  - version-based polling.
- Dashboard widgets that need aggregation or date ranges must wait for the backend items in handoff §12.
