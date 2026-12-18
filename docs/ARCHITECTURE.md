# Architecture

This document explains how Northgate Cover is built: what each piece does, how
a request travels through the system, and why there are two backends that serve
the same API. For the reasoning behind specific decisions, read the
[ADRs](../prueba/src/backend/docs/adr/). For how to run things, read the
[root README](../README.md).

## 1. The big picture

```text
                       Browser (Angular SPA)
                               │  HttpOnly session cookie + CSRF header
                               │  X-API-Version: v1
                               ▼
              ┌────────────────────────────────────┐
              │ Express server (prueba/src/frontend)│
              │  • Angular SSR (server render)      │
              │  • BFF: /api/** (session, CSRF,     │──── Redis (sessions, refresh lock)
              │    validation, errors, emails)      │──── SMTP / Mailpit (emails)
              └────────────────────────────────────┘
                               │  Bearer JWT (HS256), /api/v1/...
                               │  BFF_BACKEND=current | simple
              ┌────────────────┴─────────────────┐
              ▼                                  ▼
  ┌───────────────────────┐          ┌───────────────────────┐
  │ Main backend  :8080   │          │ Simple backend :8081  │
  │ modular monolith,     │          │ n-layer monolith,     │
  │ hexagonal, CQRS       │          │ controller→task→repo  │
  └───────────────────────┘          └───────────────────────┘
     │ write_model   ▲ read_model         │ simple schema
     ▼ outbox        │ projections        ▼ outbox
  ┌──────────────────────────────────────────────────────────┐
  │ PostgreSQL (one database, three schemas)                 │
  └──────────────────────────────────────────────────────────┘
     │ relay                                       │ relay
     ▼                                             ▼
  ┌──────────────────────────────────────────────────────────┐
  │ RabbitMQ: topic exchange northgate.events (+ northgate.dlx)│
  │  quote.#  → northgate.quote.projection   (main read model) │
  │  policy.# → northgate.policy.projection  (main read model) │
  │  quote.#, policy.# → northgate.simple.sync  (main → simple)│
  │  simple.#          → northgate.sync.from-simple (simple → main)│
  └──────────────────────────────────────────────────────────┘
```

| Component | Folder | Responsibility |
|---|---|---|
| Angular SPA | `prueba/src/frontend/src/app` | Screens. Holds no texts and no business calculations: texts come from the BFF, amounts come from backend simulation endpoints. |
| Express SSR + BFF | `prueba/src/frontend/src/api` | The only server the browser talks to. Renders pages on the server, keeps tokens away from the browser, validates input, returns one error format, sends emails, chooses the backend. |
| Main backend | `prueba/src/backend` | Business API built to scale: modular monolith, DDD, hexagonal, CQRS, outbox, idempotency. |
| Simple backend | `prueba/src/simple-backend` | Same business and same HTTP contract with a plain layered design and much less code. |
| PostgreSQL 17 | `docker-compose.yml`, `preview/compose.yaml` | Source of truth. Schemas `write_model`, `read_model` (main backend) and `simple` (simple backend). |
| RabbitMQ 4 | same | Carries integration events: main projections and the two-way sync. |
| Redis 8 | same | BFF sessions (encrypted) and the lock that makes token refresh single-flight across BFF instances. |
| Mailpit | same | Catches emails (temporary passwords) in local runs. |

## 2. Why two backends

The exercise could be solved with one small API. The repository carries two on
purpose, to show two valid ways to structure the same business and what each
one costs.

### Main backend: an architecture built to scale

`prueba/src/backend` (about 40k lines of Java in `src/main`, 8k in tests) is a
**modular monolith**: one deployable, split into business modules with hard
boundaries checked by tests.

- **Modules** (Spring Modulith): `identity`, `user`, `quotation`, `rating`,
  `policy`, `ledger`, `projection`, `operations`, `sync`, `platform`, `shared`.
  A module exposes only its `api` package; everything else is `internal`.
  `ModularArchitectureTest` (Spring Modulith `ApplicationModules.verify()`)
  fails the build when a module reaches into another one's internals.
- **Hexagonal inside each module**: `internal/domain` (aggregates, value
  objects, domain services, no framework), `internal/application` (command
  handlers, ports), `internal/adapter/in/web` (controllers),
  `internal/adapter/out/persistence` (JPA). `HexagonalArchitectureTest` keeps
  the dependency direction.
- **CQRS**: commands write to the `write_model` schema. Queries read the
  `read_model` schema, which projections fill asynchronously from events
  ([ADR 0003](../prueba/src/backend/docs/adr/0003-cqrs-projection-persistence.md)).
- **Transactional outbox + RabbitMQ**: the business change, its audit event and
  its integration events are written in one database transaction. A relay
  publishes the outbox later, with retries
  ([ADR 0004](../prueba/src/backend/docs/adr/0004-integration-events-and-asynchronous-pipeline.md)).
- **HTTP idempotency**: commands require an `Idempotency-Key`; a retry replays
  the stored response instead of running twice
  ([ADR 0002](../prueba/src/backend/docs/adr/0002-http-idempotency.md)).
- **Database guards**: triggers make the audit log, the outbox payloads and the
  premium ledger append-only, and validate policy aggregates (migrations
  `V7`, `V10`, `V15`).
- **Sessions**: server-side sessions, refresh-token rotation with reuse
  detection, Argon2 password hashes
  ([ADR 0001](../prueba/src/backend/docs/adr/0001-identity-session-security.md)).

What this buys:

- A module can become its own service later: it already talks to the others
  through an `api` package and through events, so the seam is in place.
- Reads scale apart from writes: the read model can move to a replica or a
  different store, and more consumers can be added without touching commands.
- Views can be rebuilt from the event history
  (`POST /api/operations/projections/rebuild`), and new views can be added
  later from the same events.
- Nothing is lost when the broker is down: events wait in the outbox.

What it costs:

- More moving parts to run and watch (relay, consumers, dead-letter queues,
  operations endpoints).
- Queries are eventually consistent: right after a command, `GET` may return
  404 or the previous state for a short time.
- Much more code for the same features.

### Simple backend: a plain monolith ordered by responsibility

`prueba/src/simple-backend` (about 6.7k lines in `src/main`, 1.1k in tests)
solves the same business with a classic layered design. It is simple, but
not messy: each class has one job and the folders say which.

```text
com.northgate.simple
├── config/      security (JWT, Argon2), properties, clock, API version routing
├── shared/      errors, Money, paging, enums
├── quotation/ policy/ ledger/ rating/ identity/   (business modules)
│   ├── common/  entity, repository (Spring Data JPA), model,
│   │            service (stateless business rules: premium, proration, status)
│   ├── base/    controller → interfaces → task (one use case per class),
│   │            dto/{request,response}, mapper (request → entity, entity → event),
│   │            marshaller (entity → response)
│   └── v1/      only when API v1 differs from base (none today)
└── sync/        outbox, relay, listener and importer for the two-way sync
```

- Dependencies go `v1 → base → common`, never backwards; a module only uses
  another module's `common`; `shared` uses no module. `ArchitectureTest`
  enforces this.
- State is stored directly in tables (`quotes`, `policies`, `policy_versions`,
  `cancellations`, `premium_movements`); lists are SQL queries. There is no
  read model, so reads see a command's result at once.
- Stateless tokens, no idempotency store (the header is accepted and ignored),
  no audit log, no operations endpoints. The full list of simplifications is in
  the [simple backend README](../prueba/src/simple-backend/README.md#what-is-simpler-than-the-main-backend).
- Same contract: `ApiFlowTest` checks every response against the main
  backend's OpenAPI file, so the BFF can switch backends without changes.

### When to choose each one

| Situation | Better fit |
|---|---|
| Small team, one product, moderate load, need to deliver fast | Simple backend |
| Several teams working on separate business areas | Main backend (modules with enforced boundaries) |
| Heavy or very different read traffic, reporting, new views from history | Main backend (CQRS + events) |
| Strong audit and retry guarantees (insurance ledger, regulators) | Main backend (outbox, idempotency, append-only tables) |
| Plan to split into services later | Main backend: modules are the future services |
| Read-your-writes consistency matters more than scale | Simple backend |

## 3. Life of a command

### Issue a policy in the main backend

```text
Angular ── POST /api/quotes/{id}/issue (cookie, X-XSRF-TOKEN, Idempotency-Key)
  │
BFF  1. checks session, CSRF, Origin, permission POLICY_ISSUE, body
     2. forwards to {backend}/api/v1/quotes/{id}/issue with Bearer JWT
  │
Main backend
     3. JWT check → idempotency check (actor + operation + key; same key and
        same body → stored response replayed; same key, other body → 409)
     4. PolicyIssuanceController → IssuePolicyCommandHandler (one transaction):
          a. authorize POLICY_ISSUE
          b. reject if the quote already has a policy (POLICY_ALREADY_EXISTS)
          c. load the quote through the quotation module's api
             (must be valid, not expired, review approved or not required)
          d. load the market configuration version the quote was priced with
          e. Policy.issue(...) builds the aggregate (domain, no framework)
          f. save policy + first version in write_model
          g. ledger: ISSUE premium movement
          h. quotation module marks the quote ISSUED
          i. audit event + integration events → write_model.outbox_messages
     5. commit → 201 { policyId, aggregateVersion }
  │
Asynchronous part
     6. outbox relay publishes to exchange northgate.events (policy.issued ...)
     7. consumer on northgate.policy.projection updates read_model
        (policy_summary, policy_details, policy_version_view,
         premium_movement_view); processed_events makes it idempotent;
        failures retry, then go to northgate.policy.projection.dlq
     8. GET /api/policies/{id} now returns the new policy
```

The command handler lives in
`policy/internal/application/commands/issue/IssuePolicyCommandHandler.java`;
the other commands (endorse, cancel, withdraw, approve, reject, create quote)
follow the same shape.

### The same command in the simple backend

```text
BFF → /api/v1/quotes/{id}/issue
  → ApiVersionFilter (v1 controller if any, otherwise base)
  → policy/base controller → IssuePolicyTask (@Transactional)
       → common/service rules (status, premium already on the quote)
       → common/repository (JPA): save policy, version, premium movement,
         mark quote issued
       → mapper builds the event; sync outbox row in the same transaction
  → marshaller → 201 response (same JSON as the main backend)
Later: RelayOutboxTask publishes simple.policy.* events (only if sync is on).
```

## 4. Data

One PostgreSQL database. Migrations: main backend `V1`–`V32`
(`prueba/src/backend/src/main/resources/db/migration`), simple backend
`V1`–`V6` (`prueba/src/simple-backend/src/main/resources/db/migration`).

| Schema | Owner | Main tables |
|---|---|---|
| `write_model` | main backend (commands) | `users`, `user_credentials`, `user_roles`, `authentication_sessions`, `refresh_token_history`, `refresh_token_hashes`, `market_configurations`, `market_activations`, `quotes`, `policies`, `policy_versions`, `cancellation_requests`, `premium_movements`, `audit_events`, `outbox_messages`, `idempotency_records` |
| `read_model` | main backend (projections) | `quote_summary`, `policy_summary`, `policy_details`, `policy_version_view`, `premium_movement_view`, `processed_events`, `projection_checkpoints`, `projection_staged_events` |
| `simple` | simple backend | `quotes`, `policies`, `policy_versions`, `cancellations`, `premium_movements`, `outbox`, `processed_events` |

Shared between both backends: users, credentials and roles
(`write_model.users*`, so a user works in both and actor ids match), market
configurations (versions and validity periods, edited from the Markets admin
page), and the policy number sequence (`write_model.policy_number_seq`, so
policy numbers never collide).

Money is `BigDecimal` with the currency's decimals (2 for EUR) and `HALF_UP`
rounding. The premium ledger is append-only: a correction is a new movement
(`ISSUE`, `ENDORSEMENT`, `CANCELLATION`, `CANCELLATION_REVERSAL`,
`ENDORSEMENT_REVERSAL`, `ADJUSTMENT`), never an update.

### Statuses come from dates (no scheduled job)

No status is stored and then updated when a date arrives, so there is no
cron job or Lambda to keep them current. Every status is computed when it is
read, from the dates and the business date (`asOf`, today in UTC by default):

| Policy on `asOf` | Status |
|---|---|
| before the start date | `PENDING` |
| a cancellation is already effective | `CANCELLED` |
| after the end date | `EXPIRED` |
| a cancellation is scheduled for a later date | `CANCELLATION_SCHEDULED` |
| otherwise | `ACTIVE` |

The same rule lives in `Policy.getStatus(today)` (commands),
`PolicyStatusEvaluator` (read model) and `PolicyStatusService` (simple
backend). Likewise a future-dated endorsement becomes the current version on
its effective date, and a quote expires when `expiredAt` passes
(`QuoteValidity`). List filters are SQL date predicates equivalent to the
evaluator (for example `EXPIRED` is `end_date < :asOf`), and a test checks
them on the boundary days. Details: ADR
[0003](../prueba/src/backend/docs/adr/0003-cqrs-projection-persistence.md).

Why: a status can never be stale (a failed or late job cannot leave a policy
`ACTIVE` one day too long), there is nothing extra to run or monitor, and the
ledger stays immutable.

A scheduled process is needed only to *do* something on a date: an
"expires in 30 days" email, automatic renewals or a `PolicyExpired` event for
other systems. On the single EC2 that would be a daily Spring `@Scheduled`
task in the backend (scheduling is already enabled), reusing the outbox and
the mailer; with the ECS setup in `deploy/aws/`, EventBridge Scheduler could
trigger it instead.

## 5. Messaging

| Exchange / queue | Producer → consumer | Purpose |
|---|---|---|
| `northgate.events` (topic) | both relays | All integration events. Routing keys `quote.*`, `policy.*`; the simple backend prefixes its own with `simple.` |
| `northgate.quote.projection` (`quote.#`) | main relay → main projection | Fill the quote read model |
| `northgate.policy.projection` (`policy.#`) | main relay → main projection | Fill the policy and movement read model |
| `northgate.simple.sync` (`quote.#`, `policy.#`) | main → simple | Import main-backend changes into `simple` |
| `northgate.sync.from-simple` (`simple.#`) | simple → main | Import simple-backend changes into `write_model` |
| `northgate.dlx` and `*.dlq` | — | Messages that still fail after retries |

The event envelope (id, type, aggregate id and version, correlation id,
payload) is described in
[event-contracts.md](../prueba/src/backend/docs/messaging/event-contracts.md).
How to inspect and replay failed messages is in the
[messaging runbooks](../prueba/src/backend/docs/operations/messaging-runbooks.md).

### Two-way sync between the backends

Only active with `SIMPLE_SYNC_ENABLED=true` (on in the Docker preview).

- **Main → simple**: the simple backend imports each `quote.*`/`policy.*` event
  with the same ids and `origin = CURRENT`, once (`simple.processed_events`).
- **Simple → main**: the simple backend writes events to `simple.outbox` in the
  same transaction as the change, in the main backend's envelope and with the
  same aggregate versions. The main backend's `sync` module writes them into
  `write_model` plus its own outbox row with the same event id, so its normal
  projections update the read model.
- **No loops**: an echo of an event whose id is already in `simple.outbox` is
  skipped.
- **Initial copy**: on startup the simple backend replays the main backend's
  outbox before listening (idempotent; `SIMPLE_SYNC_BACKFILL=false` skips it).
- **Known limitation**: if the same policy is changed in both backends at the
  same moment, one side sees a version conflict and the message goes to a DLQ.
  The conflict is detected, not resolved.

## 6. Security

| Layer | Mechanism |
|---|---|
| Browser ↔ BFF | `HttpOnly` session cookie (`__Host-` prefix and `Secure` on HTTPS). The browser never sees a token. CSRF token in `XSRF-TOKEN` cookie, echoed in `X-XSRF-TOKEN` on every mutation; `Origin` must be in `BFF_PUBLIC_ORIGINS`. Login limited to 10 attempts per minute per IP. |
| BFF session store | Redis, encrypted with `BFF_SESSION_SECRET`. A Redis lock makes the token refresh single-flight across instances. |
| BFF ↔ backend | Bearer access token, HS256 signed with `JWT_SECRET` (main) or `SIMPLE_JWT_SECRET` (simple). Refresh token in a cookie the BFF keeps server side. |
| Service call | `POST /api/auth/temporary-password` requires `X-Service-Key` = `BFF_SERVICE_KEY` (forgotten-password flow). |
| Passwords | Argon2 hashes; lockout after failed logins (main backend); temporary passwords force a change at first sign-in. |
| Authorization | Roles `ADMIN`, `AGENT`, `RISK_ANALYST` mapped to permissions (`QUOTE_CREATE`, `POLICY_ENDORSE`, ...). The BFF hides actions the user cannot do; the backend checks every call again. |

Details: [ADR 0001](../prueba/src/backend/docs/adr/0001-identity-session-security.md)
and [ADR 0005](../prueba/src/backend/docs/adr/0005-angular-ssr-bff.md).

## 7. Errors, idempotency and versioning

- **Errors** (NFR2): backends and BFF answer `application/problem+json` with
  `type` (`urn:northgate:error:<code>`), `title`, `status`, `detail`, `code`,
  `correlationId`, `timestamp` and, for field errors, `errors[]` of
  `{field, code, message}`. See the [contract](../prueba/especificacion/contrato-fe-be.md#errors).
- **Traceability** (NFR1): every request gets a correlation id that is carried
  into audit events and integration events.
- **Idempotency**: the browser creates one UUID per command and reuses it on
  retries; the BFF forwards it; the main backend stores the response for 24
  hours.
- **API versioning**: Angular sends `X-API-Version: v1`; the BFF calls
  `/api/v1/...`. Both backends serve `/api/v1/...`; the main backend also keeps
  `/api/...` as an alias. A new version only adds `v1`/`v2` overrides where
  something changes.

## 8. Frontend

- **SSR + BFF in one Express process**: `/api/**` goes to the BFF, everything
  else to static files and then Angular SSR. The server render calls the BFF in
  process and passes the data to the browser with `TransferState`.
- **Pages**: one folder per page, split into `components/` and a store; shared
  UI in `app/shared/ui`. Texts come from `GET /api/content/pages/{page}` in
  Spanish or English. Tailwind CSS 4 with light and dark themes.
- **No business math in the browser**: endorsement and cancellation screens
  show amounts from `POST .../endorsements/simulation` and
  `POST .../cancel/simulation`.

More in the [frontend README](../prueba/src/frontend/README.md).

## 9. How the main backend can grow

1. **Scale out**: run more backend instances behind a load balancer. Sessions
   live in the database and Redis, idempotency in the database, so instances
   are stateless.
2. **Scale reads**: move projection consumers to their own instances, point
   queries at a read replica or another store.
3. **Extract a service**: take a module (for example `ledger` or `rating`),
   give it its own database, and replace the in-process `api` calls with HTTP
   or events. The event contracts already exist.
4. **Add views**: write a new projection and fill it with the rebuild endpoint.

Deployment options for today's size are in [deploy/ec2](../deploy/ec2/README.md)
(one machine) and [deploy/aws](../deploy/aws/README.md) (ECS Fargate).
