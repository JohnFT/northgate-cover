# Simple backend

The same business as `../backend` (quotes, risk review, issue, endorse, cancel,
withdraw, movements, users) in a plain n-layer Spring Boot API: about 3.2k lines
instead of 38.7k. It is an independent API on port 8090 with its own schema
`simple` in the same PostgreSQL database.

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

## What is simpler than the main backend

- State is stored, not rebuilt from events: `quotes`, `policies`, `policy_versions`,
  `cancellations`, and `premium_movements` (insert only).
- One schema and no read model: lists are SQL queries; the policy status for the
  day is computed in SQL with the same rule as `PolicyStatusRules`.
- No Redis, idempotency keys or e-mail: login returns a token, a new user gets a
  temporary password in the response and must change it.
- No own users: it shares the main backend's user tables.
- Markets (EUR, USD, COP) come from `application.yml`.

## Run

```bash
# Same PostgreSQL as the main backend (docker compose up postgres)
DB_PASSWORD=... SIMPLE_JWT_SECRET=... ./gradlew bootRun
```

The main backend's migrations must have run (users and the policy number sequence). Swagger UI: http://localhost:8090/swagger-ui.html

## Endpoints

All of them also under `/api/v1/...`.

| Method | Path | Role |
|--------|------|------|
| POST | `/api/auth/login`, `/api/auth/password`; GET `/api/auth/me` | any |
| GET | `/api/markets` | any |
| POST | `/api/quotes`, `/api/quotes/{id}/issue` | AGENT, ADMIN |
| POST | `/api/quotes/simulations`; GET `/api/quotes`, `/api/quotes/{id}` | any |
| POST | `/api/quotes/{id}/approve`, `/api/quotes/{id}/reject` | RISK_ANALYST, ADMIN |
| GET | `/api/policies`, `/api/policies/{id}`, `/api/policies/{id}/movements` | any |
| POST | `/api/policies/{id}/endorsements/simulations`, `/cancellations/simulations` | any |
| POST | `/api/policies/{id}/endorsements`, `/cancellations`, `/cancellations/withdrawal` | AGENT, ADMIN |
| GET, POST | `/api/users`, `/api/users/{id}/enable`, `/api/users/{id}/disable` | ADMIN |

## Tests

```bash
DOCKER_HOST="unix://$HOME/.colima/default/docker.sock" \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./gradlew test
```

Unit tests for the rules, and `ApiFlowTest` over HTTP against PostgreSQL
(Testcontainers): login, quote, review, issue, endorse, cancel, withdraw, roles,
temporary password and the error shape.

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
