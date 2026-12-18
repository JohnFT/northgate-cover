# AI usage

Two AI tools were used throughout the project:

- **Claude Code** (Anthropic, model Claude Opus 5.5), in the terminal.
- **OpenAI Codex CLI** (`codex exec`), mostly for bulky, well-specified tasks
  (mechanical edits across many files, first versions of screens from design
  images, translations), always followed by a review of its diff.

The git history alone does not say which lines each tool wrote. The
[backend declaration](../src/backend/docs/ai-usage.md) details the first
backend phases.

## Who decided what

The developer decided:

- the scope and its extensions, the business rules and their edge cases
  (threshold strictly above 500,000, one pending endorsement at a time,
  withdrawal of a pending endorsement, proration with dates);
- the architecture of the main backend: modular monolith, DDD, hexagonal
  architecture, CQRS, PostgreSQL, transactional outbox and RabbitMQ;
- to add a second, simple backend with the same contract, its folder structure
  (business modules with `common`/`base`/`v1`), its shared users and the
  two-way sync;
- the screen designs (design images) and the security constraints;
- observability: Grafana rather than Kibana after the AI compared their memory
  cost on the `t4g.small`, request and event logs in the backends after seeing
  in Grafana that a correlation id only showed the BFF line, and Grafana Cloud
  (free tier) to see production;
- the test scenarios and when a step was done.

The AI tools implemented and documented under that direction: code, tests,
migrations, OpenAPI, BFF modules, Angular pages, Docker and AWS files, and this
documentation. Every change was proposed on a branch and merged by the
developer.

## How the output was checked

- Automated suites run before each merge: backend and simple backend (JUnit
  with Testcontainers), BFF and Angular (Vitest).
- Diff review of every AI change against the rules and the scope, to catch
  changes outside the request.
- The Docker preview with `node preview/check.mjs` and
  `node preview/sync-check.mjs`, plus the [manual cases](../tests/casos-manuales.md)
  in the browser.
- The simple backend's tests compare each response with the main backend's
  OpenAPI file.

## Corrections the developer asked for

| Area | What the AI did first | Correction |
|---|---|---|
| Simple backend persistence | Repositories with `JdbcTemplate` | Spring Data JPA repositories; entities own their changes (`1907ad9`) |
| Simple backend naming | Marshallers that also built objects | Marshaller = entity → response (or wire format); mapper = request → entity and entity → event payload |
| Simple backend structure | First folder layout proposed by the AI | The developer's layout: business modules first, each with `common`, `base` and `v1` only when needed (`eb0ea53`) |
| Backend selection | Backend chosen per user at sign-in (`c89cb6f`) | Reverted (`a6f9e85`); the backend is chosen only by the `BFF_BACKEND` environment variable |
| Policy screens | All design screens in one component (`25891f4`) | One page per route and one folder per shared component (`4fad286`), then every page split into components and stores (`1da3bad`, `5fc01a5`) |
| Calculations | Previews of endorsement and cancellation amounts without a backend endpoint | Developer rule: every amount shown comes from the backend, one simulation endpoint per case (`55c5cc3`) |
| Page move | The internal layout (header, menu) was lost when pages moved to folders | Restored (`5d1028f`) |
| Connection pool | Hikari durations in an incompatible format | Replaced with milliseconds |
| Account lockout docs | The integration guide described a different status | Corrected after checking that a locked account answers a generic 401 |
| Message recovery test | Did not run the documented procedure | Now runs it with the RabbitMQ plugins it needs |

Other fixes found during review:

| Commit | Fix |
|---|---|
| `2f2c9cf` | Business id validation checks only its length; compact id type selector. |
| `79bead2` | Accept localhost as well as 127.0.0.1 in the preview. |
| `48c8bf3` | Send the forgot-password form in the format the BFF expects. |
| `a8e5d1b` | Answer forgotten-password requests in constant time. |
| `eb82c54` | Mark response fields reached through nullable references as required. |
| `14a707f` | Generate the `Idempotency-Key` on plain-HTTP deployments too. |
| `cc033b4` | Table scroll regions focusable by keyboard (axe `scrollable-region-focusable` failed on the phone-size risk review in CI). |

Observability (CI/CD documentation, logs, metrics, Grafana; Claude Code only,
Codex was at its usage limit), corrected while checking it:

| Commit | What was wrong | How it was found and fixed |
|---|---|---|
| `411cbfe` | The BFF access log used flat keys (`"log.level"`) | A test log line showed that Spring Boot's ECS output nests them (`{"log":{"level":…}}`); the BFF and the Alloy parser now use the nested shape |
| `411cbfe` | Alloy saw new containers only after a minute | Found when a test container's logs never reached Loki; discovery now refreshes every 5 s |
| `2447281` | The backends wrote nothing for a normal request, so a correlation id found only the BFF line | Found when following a correlation id in Grafana; at the developer's request, one INFO line per API request and per published or consumed event, and the simple backend's events reuse the request's correlation id |
| `038b786` | No `traceId` in any backend log line | Checked in the running preview: Spring Boot's tracing module does not bring the Micrometer OpenTelemetry bridge; added it |
| — | First Grafana Cloud token belonged to another region (`prod-us-west-0`) and would have been rejected | Decoded locally (region only) before use; replaced by a token of the stack's own write policy, the old policy deleted |

Commit messages alone do not attribute each fix to a specific tool.
