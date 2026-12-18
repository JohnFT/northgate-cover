# Simple backend

The same business as `../backend` (quotes, risk review, issue, endorse, cancel,
withdraw, movements, users, markets) in a plain n-layer Spring Boot API: about
6.7k lines of Java instead of about 40k. It is an independent API on port 8081
with its own schema `simple` in the same PostgreSQL database.

**Where this fits.** The main backend shows an architecture built to scale
(modules, CQRS, outbox). This one shows the same business as a plain monolith
ordered by responsibility, with the same HTTP contract, so the BFF can use
either one (`BFF_BACKEND=simple`). See
[docs/ARCHITECTURE.md](../../../docs/ARCHITECTURE.md#2-why-two-backends) for the
comparison and when to choose each.

## Structure

By business module first, then by layer. In each module `common` holds what does not
depend on the API version, `base` is the default API and `v1` (created only when
version 1 changes something) holds just the overrides, with the same folders.

```
com.northgate.simple
├── SimpleApplication.java
├── config/              security (JWT, Argon2), properties, clock, version routing
├── shared/              exception/ (errors), dto/ (Money, Reason), model/ (PageResult),
│                        web/ (Actor, Paging), util/, constants/ (enums)
├── quotation/
│   ├── common/          entity/, repository/, model/, service/ (quote status)
│   └── base/            controller/, interfaces/, task/, dto/{request,response}/,
│                        marshaller/ (entity → response), mapper/ (request → entity)
├── policy/              common/ (entities, repositories, proration, status) + base/
├── ledger/              common/ (premium movements) + base/ (GET movements)
├── rating/              common/ (markets, premium calculation) + base/ (GET markets)
├── identity/            common/ (shared users, credentials, tokens) + base/ (auth, users)
└── sync/                outbox, relay, listener, importer of the main backend's events
```

- `task` is one use case: it orchestrates, owns the transaction and is called by a
  controller through its interface. `common/service` is stateless business logic
  reused by tasks (premium calculation, proration, statuses).
- Dependencies, checked by `ArchitectureTest`: `v1 → base → common`, never backwards;
  a module only uses another module's `common`; `shared` uses no module.
- A versioned class carries the version in its name (`QuoteV1Controller`) so it never
  clashes with the default one.

## Versions

Default controllers serve `/api/...`. A request to `/api/v1/x` is served by a v1
controller mapped to `/api/v1/x` if there is one, otherwise by the default one of
`/api/x` (`ApiVersionFilter`, before security). The main backend accepts `/api/v1/...`
as well, so the BFF can call either backend with the same path.

## Users

There is no own user table: the simple backend uses the main backend's
`write_model.users`, `user_credentials` and `user_roles` (roles ADMIN, AGENT,
RISK_ANALYST; Argon2 hashes), with its rules: a new user gets a temporary password,
signing in with it activates it and forces a change. A user created or changed in
one backend works in the other, and actor ids are the same in both.

## Same contract as the main backend

Paths, request and response JSON, status codes, error body (problem+json with
`code`) and session handling are the main backend's, so the BFF can call either
one. `ApiFlowTest` checks every answer against the main backend's OpenAPI
(`prueba/src/backend/docs/api/openapi.json`, `support/OpenApiContract`).

- Session: `GET /api/auth/csrf` sets `XSRF-TOKEN`; login, refresh and logout need
  it echoed in `X-XSRF-TOKEN`. Login returns the access token and sets the
  `northgate_refresh` HttpOnly cookie (path `/api/auth`); refresh rotates it inside
  the same absolute session (30 days).
- New users sign in first with their identification number and must change it;
  `POST /api/auth/temporary-password` (header `X-Service-Key`, the BFF's key) stores
  a reset password the BFF emails, with the same throttle.
- Authorization uses the main backend's role → permission table.

## What is simpler than the main backend

- State is stored, not rebuilt from events: `quotes`, `policies`, `policy_versions`,
  `cancellations`, and `premium_movements` (insert only).
- One schema and no read model: lists are SQL queries; the policy status for the
  day (or `asOf`) is computed in SQL with the same rule as `PolicyStatusService`.
- Stateless tokens: no session table, no Redis. Logout clears the cookie, the
  refresh token itself just expires; a refresh reads the user again, so a
  deactivated user loses access on the next refresh.
- No idempotency store: the `Idempotency-Key` header is accepted and ignored.
- No failed-login lockout counter (an existing lock is respected), no audit log.
- Endorsements do not reconcile later versions (no `ADJUSTMENT` movements).
- No operations endpoints (outbox, projections): there is no read model to manage.
- No own users: it shares the main backend's user tables.
- Markets (EUR, USD, COP) are the main backend's tables
  (`write_model.market_configurations`, `market_activations`), shared like the users.

## Run

```bash
# Same PostgreSQL as the main backend (docker compose up -d at the repository root).
# bootRun reads the repository's .env (DB_PASSWORD, SIMPLE_JWT_SECRET, BFF_SERVICE_KEY...).
./gradlew bootRun
```

The main backend's migrations must have run (users, markets and the policy number sequence),
so start the main backend at least once first.

Swagger UI: http://localhost:8081/swagger-ui.html (on by default). Run
`GET /api/auth/csrf`, then `POST /api/auth/login`, and paste the `accessToken` in
**Authorize**. More in [docs/RUNNING.md](../../../docs/RUNNING.md#4-using-swagger).

## Endpoints

All of them also under `/api/v1/...`.

| Method | Path | Permission |
|--------|------|------------|
| GET | `/api/auth/csrf` | public |
| POST | `/api/auth/login`, `/api/auth/refresh`, `/api/auth/logout` | public + CSRF |
| POST | `/api/auth/temporary-password` | `X-Service-Key` |
| GET | `/api/auth/me`; POST `/api/auth/change-password` | signed in |
| POST | `/api/users` | USER_CREATE |
| GET | `/api/roles` | ROLE_ASSIGN |
| GET | `/api/quotes/markets`; POST `/api/quotes`, `/api/quotes/simulations` | QUOTE_CREATE |
| GET | `/api/quotes`, `/api/quotes/{id}` | QUOTE_READ |
| POST | `/api/quotes/{id}/approve`, `/api/quotes/{id}/reject` | QUOTE_APPROVE, QUOTE_REJECT |
| POST | `/api/quotes/{id}/issue` | POLICY_ISSUE |
| GET | `/api/policies`, `/api/policies/{id}`, `/api/policies/{id}/movements` | POLICY_READ |
| POST | `/api/policies/{id}/endorsements/simulation`, `/api/policies/{id}/endorsements`, `/api/policies/{id}/endorsements/{versionNumber}/withdraw` | POLICY_ENDORSE |
| POST | `/api/policies/{id}/cancel/simulation`, `/api/policies/{id}/cancel` | POLICY_CANCEL |
| POST | `/api/policies/{id}/cancellation/withdraw` | POLICY_WITHDRAW_CANCELLATION |
| GET, POST, DELETE | `/api/markets`, `/api/markets/versions`, `/api/markets/periods`, `/api/markets/periods/{id}/end`, `/api/markets/periods/{id}` | MARKET_MANAGE |

## Tests

```bash
DOCKER_HOST="unix://$HOME/.colima/default/docker.sock" \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./gradlew test
```

Unit tests for the rules, and `ApiFlowTest` over HTTP against PostgreSQL
(Testcontainers): session (CSRF, refresh cookie), quote, review, issue, endorse,
cancel, withdraw, users and permissions, temporary password, versions and the error
shape, each answer checked against the main backend's OpenAPI. `ArchitectureTest`
keeps the folder rules.

## Two-way sync with the main backend

Off by default; `SIMPLE_SYNC_ENABLED=true` turns it on (RabbitMQ settings as the main backend).

- **Main → simple.** Queue `northgate.simple.sync` (bound to `quote.#`, `policy.#`).
  `ImportCurrentEventTask` applies each event with the same ids and `origin = CURRENT`,
  once (`processed_events`).
- **Simple → main.** Every task writes its events to `simple.outbox` in its own
  transaction, in the main backend's envelope and payloads, numbered with the
  same aggregate versions. `RelayOutboxTask` publishes them with routing keys
  prefixed `simple.` to the queue `northgate.sync.from-simple`, which the main
  backend imports.
- **No loops.** The main backend re-emits what it imports with the same event id;
  when that echo comes back, it is skipped because the id is in `simple.outbox`.
- Policy numbers come from the main backend's `write_model.policy_number_seq`, so
  they never collide.
