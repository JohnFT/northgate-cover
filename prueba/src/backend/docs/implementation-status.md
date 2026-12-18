# Implementation status checklist

> **Snapshot of the backend phase (2026-12-17).** Later work (simple backend, sync, simulations, endorsement withdrawal, market administration, new screens) is not listed here. For the current state, see the [root README](../../../../README.md) and [docs/ARCHITECTURE.md](../../../../docs/ARCHITECTURE.md).

Last updated: 2026-12-17. Details: `final-report.md`.

| # | Step | Status |
|---|---|---|
| 1 | Inspect repository and existing changes | ✅ |
| 2 | Baseline verification (196 tests, 21 failures: shared pool closed) | ✅ fixed |
| 3 | Compilation | ✅ |
| 4 | Event contract defects (QuoteRejected type, aggregate type, sequencing) | ✅ |
| 5 | `versionEventCount`, schema 2, V23, ADR 0004 | ✅ |
| 6 | Transactional outbox publication (claim, lease, fencing) | ✅ |
| 7 | RabbitMQ publisher (confirms, returns, persistent, headers) | ✅ |
| 8 | Retry with backoff, scheduler, exhausted to FAILED, replay | ✅ |
| 9 | Messaging topology: user and identity events audit-only | ✅ approved 2026-12-17; replay guard added |
| 10 | RabbitMQ listeners reusing `ProjectionEventProcessorInterface`, DLQ | ✅ |
| 11 | Projection recovery, monitoring, bounded lock waits, inbox retention documented | ✅ (retention job on roadmap) |
| 12 | Query REST API (6.23) | ✅ |
| 13 | Business rules review (rating, quotation, policy, ledger, auth) | ✅ verified by end-to-end tests; no rule changed |
| 14 | Swagger UI / OpenAPI (6.24) and exports | ✅ |
| 15 | Test infrastructure: isolated containers, no silent skips | ✅ |
| 16 | Tests: unit, PostgreSQL, RabbitMQ, REST, architecture, scenarios A–H | ✅ 259/259 |
| 17 | Documentation (6.26) | ✅ |
| 18 | Angular handoff (6.27) | ✅ |
| 19 | Final quality review (6.28), readiness independent of RabbitMQ | ✅ |
| 20 | `clean compileJava`, `test`, `check`, `bootJar` | ✅ all successful |
| 21 | Final report, AI usage, traceability, interview prep | ✅ (traceability inferred) |

## Open items for the developer

- Decisions approved 2026-12-17 (`final-report.md` §4); `cookies.txt` unstaged and ignored.
- Map the inferred traceability to the original assessment requirements.
- Commit using the suggested sequence (`final-report.md` §5).
