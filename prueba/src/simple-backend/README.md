# Simple backend

The same business as `../backend` (quotes, risk review, issue, endorse, cancel,
withdraw, movements, users) in a plain n-layer Spring Boot API: about 3.2k lines
instead of 38.7k. It is an independent API on port 8090 with its own schema
`simple` in the same PostgreSQL database.

## Structure

`defaults` holds the whole application. `v1` holds only what version 1 of the API
changes, with the same folders; anything it does not define is taken from `defaults`.

```
com.northgate.simple
├── defaults/
│   ├── controllers/    HTTP only: validate, read the actor, call a task through its interface
│   ├── interfaces/     one contract per use case (CreateQuoteTaskInterface…)
│   ├── tasks/          business logic, one use case per class (quote, policy, user, sync)
│   ├── rules/          pure rules: rating, proration, policy and quote status, markets
│   ├── repositories/   Spring Data JPA
│   ├── models/         entity/ (JPA), enums, Market, PremiumBreakdown, filters
│   ├── beans/          request/ and response/ (the endpoint JSON), event/ (the envelope)
│   ├── marshallers/    entity → endpoint response (QuoteMarshaller, PolicyMarshaller…)
│   ├── mappers/        request → entity, entity → event payload
│   ├── messaging/      RabbitMQ listener and event serialization
│   ├── config/         security (JWT, Argon2), properties, version routing
│   └── exceptions/
└── v1/                 only the overrides of version 1 (same folders)
```

A request flows `controller → interface → task → rules + repository → marshaller → response`,
and a message `listener → serializer → task → repository`.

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
