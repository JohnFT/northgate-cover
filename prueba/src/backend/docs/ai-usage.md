# AI usage disclosure

This backend was built by the developer with AI assistance (Claude Code, Anthropic, model Claude Opus 5.5).
This document separates who decided what, what was verified automatically, and what still needs human review.
It covers the session of 2026-12-17 that completed Phases 6.21 and 6.23–6.28. Earlier phases have their own
history in git.

## 1. Developer decisions (inputs to the AI)

- The architecture: modular monolith, DDD, hexagonal, CQRS, transactional outbox, RabbitMQ, PostgreSQL, Spring
  Boot 4.2, Java 21.
- The prompt "Complete Backend Implementation, Integration and Final Verification". It fixed the scope,
  execution order, endpoint list, Swagger settings, security constraints and test scenarios A–H.
- Constraints given explicitly:
  - no commits or pushes;
  - no AWS;
  - no modification of applied migrations;
  - no access to developer databases or brokers;
  - no invented requirements, error codes or endpoints;
  - `OUTBOX_PUBLISHER_ENABLED` off by default;
  - no catch-all queue;
  - never delete failed messages;
  - no CSRF or authentication weakening for Swagger.
- Existing code, ADRs 0001–0003 and the domain rules: the AI built on them and did not redesign them.

## 2. AI-assisted work (proposed and written by the AI, within those constraints)

| Area | AI contribution |
|---|---|
| Event contract | Diagnosed the four contract defects. Designed envelope schema 2 (`versionEventCount`), gap-free sequencing and legacy compatibility. Wrote V23. |
| Outbox publication | Claim, lease and fencing design; the RabbitMQ adapter with confirms and returns; retry with jittered backoff; scheduler lifecycle; metrics; audited replay. |
| Consumers | Strict envelope reader, failure classifier, listener with bounded in-place retry and DLQ, bounded checkpoint lock waits. |
| Query API and operations | Controllers, DTOs, validation, the `operations` module (chosen to avoid a module cycle), the projection rebuild. |
| OpenAPI | Springdoc 3.3.0 integration, annotations, Problem Details schema, export task. |
| Tests | Test infrastructure (isolated Testcontainers, skipped-test guard), 51 new tests, scenarios A–H. |
| Documentation | ADR 0004, event contracts, AsyncAPI, runbooks, testing guide, frontend handoff, this file and the final report. |

### Defects the AI found in existing code while testing (fixed)

1. Hikari `connection-timeout: 5s` / `max-lifetime: 30m` in `application.yml` cannot bind (Hikari expects
   milliseconds), so the application could not start. These values were introduced earlier in this same AI
   session and were caught by the first isolated context test.
2. The CSRF matcher used `getServletPath()`. Protection depended on the DispatcherServlet mapping and was
   inactive under MockMvc. It was replaced by `PathPatternRequestMatcher` with the same endpoints and methods.
3. The publisher could re-claim a message within one cycle once its backoff had elapsed, burning all attempts
   during an outage. Claims are now bounded by the cycle start.
4. A PostgreSQL lock timeout (SQLSTATE 55P03) surfaced as a non-transient exception. It is now classified by
   SQLSTATE.
5. A test-infrastructure defect: a shared Hikari pool was closed by one test context, causing 21 baseline
   failures.

## 3. Automated verification (executed, not assumed)

Run on 2026-12-17 from `backend/`, with Docker through Colima and Testcontainers:

| Command | Result |
|---|---|
| `./gradlew clean compileJava` | BUILD SUCCESSFUL |
| `./gradlew test` | 252 run, 252 passed, 0 failed, 0 skipped |
| `./gradlew check --rerun-tasks` | BUILD SUCCESSFUL, 252/252 (check contains only `test`; no static analysis is configured) |
| `./gradlew bootJar` | BUILD SUCCESSFUL, `build/libs/insurance-0.0.1-SNAPSHOT.jar` |
| `./gradlew exportOpenApi` | 2/2 passed; regenerated documents byte-identical to the committed ones |

One full-suite run had a single timeout in a DLQ assertion
(`ProjectionDeliveryEndToEndTest#unsupportedSchemaAndMalformedMessagesAreDeadLetteredNotDropped`). The test
helper was made order-independent, and five consecutive full runs passed afterwards (including the final
verification runs). The root cause was not
proven conclusively; watch this test in CI.

What was **not** verified:

- the application running against the developer's own PostgreSQL/RabbitMQ (deliberately not touched);
- an actual browser or Angular client;
- performance or load;
- AWS deployment (out of scope);
- multiple application instances publishing concurrently (covered by design and by `SKIP LOCKED`/fencing at
  the SQL level, but not by a multi-JVM test).

## 4. Developer decisions taken after review (2026-12-17)

The developer approved the four architectural decisions with additional requirements. Each requirement was
then implemented or verified:

| Decision | Developer requirement | How it was met |
|---|---|---|
| User and identity events are audit-only | Preserve history. Retired `user.*` events must not be replayable through the generic endpoint. | `OutboxReplayPolicy` and 409 `OUTBOX_MESSAGE_NOT_REPLAYABLE`. The `replayable` flag in the failed list. Rows are never deleted (trigger). Tests: `OutboxReplayPolicyTest`, `OutboxPublicationIntegrationTest#retiredAuditOnlyEvents…` |
| Replay resets attempts | Keep the `eventId` and immutable content. Audit the actor, reason, timestamp and previous failure. | Already implemented. The test now asserts every audit field. |
| 5 retries, then DLQ | Configurable limits. An executable, documented DLQ recovery. Outage implications documented. | Environment variables for all retry limits. The runbook 2 shovel procedure runs in a test. Runbooks 6–7. |
| ACTIVE filter | Include scheduled cancellations while covered, exclude them from the effective date | Existing SQL confirmed. New boundary test `activeFilterKeepsAScheduledCancellationOnlyUntilItsEffectiveDate`. |
| Git security | Unstage `cookies.txt` without reading it. Scan staged files. | `git rm --cached -- cookies.txt`, now ignored (`.gitignore:50`). Staged inventory scanned by name and masked value class; no secrets found (`final-report.md` §5). |

### Issues found by the AI in this round (fixed)

1. **Runbook 2 could not be executed as written.** "Move messages" needs the shovel plugins, which the
   docker-compose broker does not enable. The runbook now gives the exact commands, and the commands are
   executed by `ProjectionDeliveryEndToEndTest#deadLetteredMessagesAreRecoveredWithTheDocumentedShovelProcedure`.
2. **The previous frontend handoff was wrong about locked accounts.** It said locked credentials return 403.
   Login actually returns the generic 401 `AUTHENTICATION_FAILED` for locked accounts too, which is correct
   behaviour against account enumeration. The handoff was corrected after checking the code.

## 5. Still requiring human review

1. **Requirements traceability:** the assessment, RFC and specification documents are not in the
   repository. The R01–R07/NFR01–NFR02 mapping in `final-report.md` is pending developer verification.
2. Security review of:
   - `SecurityConfiguration` (CSRF matcher change, documentation matchers);
   - the operations endpoints (rebuild is destructive and synchronous).
3. Production retry budgets (runbook 6): the defaults tolerate about 2–4 minutes of broker outage and about
   7.5 s of database trouble per consumed message.
4. The OpenAPI descriptions and `frontend-handoff.md` wording. Both were checked against the code, but the
   developer owns the published contract.
5. The TypeScript generator commands in the handoff were not executed.
