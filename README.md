# Northgate Cover — Small Business Policies

## Overview

Northgate Cover is the answer to the "Small Business Policies" technical
exercise. An insurance agent quotes a small business (activity and insured
value), a risk analyst approves or rejects quotes above the risk threshold,
the agent issues a one-year policy, changes the insured value with
endorsements, cancels it, and reviews every premium movement. Amounts are in
EUR with two decimals (USD and COP markets exist as an extension).

The same business is implemented by **two backends** behind one Angular
frontend: one shows an architecture built to scale, the other a plain monolith
ordered by responsibility. [Why two backends](#why-two-backends) explains the
reason; [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains everything in
depth.

## Reviewer's tour (10 minutes)

Start the stack with `./preview.sh` (see [Quick start](#quick-start-docker)),
sign in at http://127.0.0.1:4201/login as `admin` and follow the business from
quote to ledger. The language switch at the top right changes between Spanish
and English. (If you received a link to the hosted demo, the same tour works
there.)

1. **Dashboard.** Counters, what needs attention and the latest quotations and
   policies.

   ![Dashboard](docs/images/dashboard.png)

2. **Quote (R01).** *New quotation*: business name, identification and
   activity; then insured value and start date. Step 3 compares three
   coverage options priced by the backend (premium = insured value × rate per
   thousand, never below the minimum). Create it with a short note.

   ![Simulation step of the quotation wizard](docs/images/quote-simulation.png)

3. **Risk review (R02).** Repeat with an insured value above €500,000: the
   quotation waits in *Risk review* until an analyst approves or rejects it,
   with a reason that stays in the audit trail.

   ![Risk review queue](docs/images/risk-review.png)

4. **Issue (R03).** From a ready quotation, *Issue policy*: a one-year policy
   with its first premium movement.

5. **Endorse (R04).** *Create endorsement* with a new insured value and a
   future date. The panel shows how the backend computes the prorated
   difference. Only one endorsement can be pending; *Withdraw endorsement*
   cancels it before it takes effect.

   ![Endorsement with its calculation](docs/images/endorsement.png)

6. **Cancel (R05).** *Cancel policy* with a date and reason shows the prorated
   refund; a scheduled cancellation can be withdrawn.

7. **Ledger (R06).** The *Movements* tab: issue, endorsements, refunds and
   their reversals. Nothing is edited or deleted; corrections are new
   compensating movements.

   ![Policy with versions and movements](docs/images/policy.png)

8. **Same app, other backend.** http://localhost:4202 is the same frontend on
   the simple backend. Data created on one side appears on the other (two-way
   sync).

9. **On a phone.** The screens adapt to a narrow window; the browser tests
   run every flow at phone size too.

   <img src="docs/images/mobile-wizard.png" alt="Quotation wizard on a phone" width="260">

Every step above is also an automated browser test
([prueba/tests/e2e](prueba/tests/e2e/README.md)), run in CI against both
backends and at phone size.

## Repository layout

```text
.
├── README.md                 this file
├── PREVIEW.md                the whole stack in Docker on your machine
├── docs/ARCHITECTURE.md      how the system works, component by component
├── docs/RUNNING.md           URLs, Swagger, and how to start each app on its own
├── docs/CI-CD.md             GitHub: branch model, CI, rules on main, deploy to AWS
├── docs/OBSERVABILITY.md     JSON logs, correlation id, metrics, local Grafana + Loki
├── prueba/
│   ├── especificacion/       specification written before the code: scope,
│   │                         acceptance criteria, assumptions, FE↔BE contract, AI usage
│   ├── src/backend/          main backend: Spring Boot 4.2, Java 21, Gradle (port 8080)
│   ├── src/simple-backend/   simple backend: Spring Boot 4.2, Java 21, Gradle (port 8081)
│   ├── src/frontend/         Angular 22 SPA + Express server (SSR and BFF)
│   └── tests/                index of the test suites and the manual test cases
├── docker-compose.yml        infrastructure for local development (PostgreSQL,
│                             RabbitMQ, Redis, Mailpit)
├── preview.sh, preview/      one-command Docker preview and its check scripts
├── deploy/ec2/               deploy on one AWS EC2 machine (step by step)
├── deploy/aws/               deploy on AWS ECS Fargate
├── .env.example              template for local development variables
└── secrets/                  git-ignored; created by ./preview.sh (generated passwords)
```

## Architecture at a glance

```text
Browser (Angular) ──cookie + CSRF──▶ Express: Angular SSR + BFF ──▶ Redis (sessions)
                                            │                  └──▶ Mailpit / SMTP
                                            │ Bearer JWT, /api/v1/...
                                            │ BFF_BACKEND=current|simple
                          ┌─────────────────┴──────────────────┐
                          ▼                                    ▼
                 Main backend :8080                  Simple backend :8081
                 (modular, CQRS, outbox)             (controller → task → repository)
                          │  write_model / read_model          │  simple
                          └──────────────▶ PostgreSQL ◀────────┘
                          │                                    │
                          └────────▶ RabbitMQ (events) ◀───────┘
                     projections fill read_model; two-way sync between the backends
```

- The **browser** only talks to the Express server. It never receives an access
  token: it holds an `HttpOnly` session cookie.
- The **BFF** (Backend for Frontend) checks the session, CSRF and input, calls
  the chosen backend with a JWT, and returns one error format.
- The **backends** own the business rules. Every amount shown in the UI comes
  from them, including the endorsement and cancellation previews
  (simulation endpoints).
- **PostgreSQL** is the source of truth; **RabbitMQ** carries events;
  **Redis** stores BFF sessions; **Mailpit** catches emails locally.

## Why two backends

The exercise asked for one API. The same API is built twice to show two valid
ways to organize it and what each costs. Both serve exactly the same HTTP
contract (the simple backend's tests check every response against the main
backend's OpenAPI file), share users and market configuration, and keep each
other's data in sync through RabbitMQ. The BFF calls one of them, chosen with
the `BFF_BACKEND` environment variable.

| | Main backend (`prueba/src/backend`) | Simple backend (`prueba/src/simple-backend`) |
|---|---|---|
| Goal | Show an architecture that can grow: more load, more teams, later split into services | Show the same business as a plain monolith, ordered by responsibility |
| Style | Modular monolith (Spring Modulith), DDD, hexagonal ports and adapters per module | n-layer: controller → task (one use case per class) → service / repository |
| Writes and reads | CQRS: commands write `write_model`; queries read `read_model`, filled by projections from events | One schema `simple`; queries are SQL over the same tables |
| Consistency of queries | Eventual (a new record may take a moment to appear) | Immediate |
| Reliability | Transactional outbox, retries, dead-letter queues, HTTP idempotency store, audit log, append-only ledger enforced by triggers | Outbox only for the sync; `Idempotency-Key` accepted but not stored; no audit log |
| Sessions | Server-side sessions, refresh-token rotation and reuse detection, lockout | Stateless JWT and refresh cookie |
| Operations | Endpoints to inspect and replay the outbox and rebuild projections | None (nothing to rebuild) |
| Size (Java lines, `src/main` / `src/test`) | ~40,100 / ~8,100 | ~6,700 / ~1,100 |
| Boundaries enforced by | `ModularArchitectureTest`, `HexagonalArchitectureTest`, `ProjectionArchitectureTest` | `ArchitectureTest` |
| Choose it when | Several teams, heavy or varied reads, strict audit, plan to extract services | Small team, moderate load, delivery speed and read-your-writes matter most |

The frontend uses the main backend by default. Details, diagrams and the
growth path are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#2-why-two-backends).

## Quick start (Docker)

You only need Docker with Compose v2 and OpenSSL. The images compile the code
themselves (Gradle and Angular run inside Docker), so the first start takes a
few minutes.

```sh
./preview.sh                                   # build and start everything
grep '^PREVIEW_PASSWORD=' secrets/preview/.env # password of the admin user
```

| What | Where |
|---|---|
| Application | http://127.0.0.1:4201/login — user `admin` (or `admin@northgate.test`) and the password above |
| Same application on the simple backend | http://localhost:4202/login (as `localhost`, so its session cookie stays separate) |
| Emails (temporary passwords) | Mailpit at http://127.0.0.1:8026 |
| Main backend | http://127.0.0.1:8080 |
| Simple backend | http://127.0.0.1:8081 |

| Command | Use |
|---|---|
| `./preview.sh` | Build and apply code changes |
| `./preview.sh ps` | Service status |
| `./preview.sh logs --tail 80 backend` | Last backend log lines (also `simple-backend`, `frontend`...) |
| `./preview.sh stop` / `./preview.sh start` | Stop / resume without losing data |
| `./preview.sh down` | Remove the containers, keep the data volumes |
| `BFF_BACKEND=simple ./preview.sh` | Run the frontend against the simple backend |

Swagger pages in the preview (all turned on):

| API | Swagger UI |
|---|---|
| BFF (what the browser calls, session cookie) | http://127.0.0.1:4201/api/docs |
| Main backend (Bearer token) | http://127.0.0.1:8080/swagger-ui.html |
| Simple backend (Bearer token) | http://127.0.0.1:8081/swagger-ui.html |

How to sign in from each Swagger page, every URL per environment and how to
start each application on its own: [docs/RUNNING.md](docs/RUNNING.md).

The preview generates its secrets once in `secrets/preview/.env`
(git-ignored); keep that folder as long as you keep the volumes. It uses plain
HTTP and development cookies: never expose it to the Internet. More in
[PREVIEW.md](PREVIEW.md).

## Local development (apps outside Docker)

Short version below; [docs/RUNNING.md](docs/RUNNING.md) explains each
application on its own (what it needs, how to start it, how to check it is up).

Requirements: Java 21, Node.js 24 or later, Docker for the infrastructure.

1. Copy `.env.example` to `.env` and fill in the secrets (see [CONFIGURATION.md](docs/CONFIGURATION.md))
   (`openssl rand -base64 48`). Set `OUTBOX_PUBLISHER_ENABLED=true` and
   `PROJECTION_CONSUMERS_ENABLED=true`, otherwise the main backend's queries
   never see new data. To create the first admin, set the
   `ADMIN_BOOTSTRAP_*` variables once
   ([administrator bootstrap](prueba/src/backend/docs/operations/administrator-bootstrap.md)).
2. `docker compose up -d` starts PostgreSQL (5432), RabbitMQ (5672, console
   15672), Redis (6379) and Mailpit (SMTP 1025, inbox http://localhost:8025).
3. `cd prueba/src/backend && ./gradlew bootRun` (port 8080).
4. Optional: `cd prueba/src/simple-backend && ./gradlew bootRun` (port 8081;
   needs the main backend's migrations to have run). Set
   `SIMPLE_SYNC_ENABLED=true` in `.env` to sync both.
5. `cd prueba/src/frontend && npm install && npm run dev`
   (http://localhost:4200, BFF Swagger at http://localhost:4200/api/docs).

All three read the same `.env` at the repository root. Stop the preview first
(`./preview.sh stop`): it uses ports 8080 and 8081 too.

## Testing

The test suites live next to the code (where Gradle and Angular expect them);
[prueba/tests/](prueba/tests/) indexes them.

```sh
(cd prueba/src/backend && ./gradlew test)               # JUnit + Testcontainers
(cd prueba/src/simple-backend && ./gradlew test)        # JUnit + Testcontainers, contract check
(cd prueba/src/frontend && npm ci && npm run test:bff)  # BFF (Vitest, Redis in Testcontainers)
(cd prueba/src/frontend && npm test)                    # Angular components (Vitest)
```

Testcontainers needs Docker running. With Colima, point it at the socket of
your Colima profile first:

```sh
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

With the preview running:

- `node preview/check.mjs`: sign-in, queries, server-rendered pages, sign-out.
- `node preview/sync-check.mjs`: creates a policy in each backend, checks it
  reaches the other one and endorses it from the other side.
- `prueba/tests/e2e/run-in-docker.sh`: Playwright drives a real browser
  through the main flows (quote, risk review, issue, endorse, withdraw the
  endorsement, cancel, withdraw the cancellation, movements) against both
  backends and at phone size. It checks the amounts and compares screenshots
  of key panels. `--grep @a11y` runs the axe-core WCAG 2.1 AA scan of every
  main screen instead. See [prueba/tests/e2e](prueba/tests/e2e/README.md).
- [Manual test cases](prueba/tests/casos-manuales.md): browser walkthroughs
  with the expected result.

The [acceptance criteria](prueba/especificacion/criterios-aceptacion.md) link
each requirement to the test that proves it.

### Continuous integration and regression

[.github/workflows/ci.yml](.github/workflows/ci.yml) runs only for what is
about to reach `main`, to stay within the free Actions minutes: on every pull
request into `main` and by hand (*Actions → CI → Run
workflow*). Pushes to `develop` or feature branches do not start it, and the
deploy after the merge does not run it again: `main` only takes pull requests
with green CI. The full pipeline, the ruleset on `main` and the deploy are
described in [docs/CI-CD.md](docs/CI-CD.md).

1. In parallel: main backend tests, simple backend tests, BFF tests, Angular
   tests and the production build of the frontend.
2. Regression: when those pass, it starts the whole stack with `./preview.sh`
   and runs, as separate steps:
   - `preview/check.mjs` and `preview/sync-check.mjs`;
   - the Playwright main flows against both backends and at phone size, with
     screenshot comparison;
   - **accessibility**: an axe-core WCAG 2.1 A/AA scan of every main screen
     (sign-in, dashboard, lists, risk review, markets, users, each wizard
     step, quotation, policy tabs, endorsement and cancellation forms). A
     serious or critical violation fails the build.

   A change that breaks the frontend, the BFF, a backend, the sync between
   them, the look of a key screen or its accessibility fails the build.
   Service logs and the Playwright report are kept when it fails.

## Main user flows and business rules

1. **Quote** (R01): business, activity, insured value, start date. Premium =
   insured value × rate per thousand / 1,000, with a 1.10 loading above
   500,000 EUR, never below the minimum premium (150.00 EUR). `BigDecimal`, 2
   decimals, `HALF_UP`. A quote is valid for up to 30 days.
2. **Risk review** (R07): if the insured value is **greater than 500,000 EUR**
   (strict, set in the market configuration), the quote waits for review and a
   risk analyst must approve it before it can be issued.
3. **Issue** (R03): one policy per quote, valid one year
   (`start.plusYears(1).minusDays(1)`, inclusive), first premium movement.
4. **Endorse** (R04): change the insured value from an effective date. A new
   version is created and the premium difference is prorated over the days
   left. Only **one pending endorsement** at a time
   (`ENDORSEMENT_ALREADY_SCHEDULED`); a pending one can be **withdrawn** before
   it takes effect (compensating `ENDORSEMENT_REVERSAL` movement).
5. **Cancel** (R05): prorated refund from the effective date; a future
   cancellation can be withdrawn before it takes effect.
6. **Movements** (R06): append-only premium ledger with the net premium.
7. **Search** (R02): quotes and policies with filters and paging.
8. **Administration**: users and roles (`ADMIN`, `AGENT`, `RISK_ANALYST`),
   market configuration with versions and validity periods (changing a rule
   means a new version; existing quotes keep theirs).

Endorsement and cancellation previews come from
`POST /api/policies/{id}/endorsements/simulation` and
`POST /api/policies/{id}/cancel/simulation`: the browser does no business math.

## Specification

[prueba/especificacion/](prueba/especificacion/) was written before the code:

- [Scope](prueba/especificacion/alcance.md): requirements R01–R07, NFRs and extensions
- [Acceptance criteria](prueba/especificacion/criterios-aceptacion.md): Given/When/Then with links to tests
- [Assumptions](prueba/especificacion/supuestos.md): calculations, dates, retries
- [FE ↔ BE contract](prueba/especificacion/contrato-fe-be.md): every route, its backend call and the error format
- [AI usage](prueba/especificacion/uso-ia.md)

## Key decisions and trade-offs

- **Two backends, one contract**: shows both styles and proves the frontend
  does not depend on the backend's design. Cost: two codebases and a sync to
  maintain.
- **CQRS with projections** (main): fast, rebuildable views and a seam for
  scaling reads. Cost: eventual consistency and more infrastructure.
- **Transactional outbox** (main): no lost events, retries after broker
  outages. Cost: a relay to run and dead-letter queues to watch.
- **BFF with SSR**: tokens never reach the browser and pages render on the
  server. Cost: Redis for sessions and one more server.
- **Calculations only in the backend**: one source of truth for money, at the
  price of one simulation call per preview.
- **Beyond the brief**: authentication and roles, USD/COP markets, market
  administration. They make the scenario realistic; EUR is the default market
  and the brief's rules use it.

The ADRs in [prueba/src/backend/docs/adr/](prueba/src/backend/docs/adr/) give
the full reasoning (sessions, idempotency, projections, events, BFF).

## Observability

The BFF and both backends write JSON logs (ECS) that share one correlation id
per user action, from the browser request through the outbox and RabbitMQ to
the simple backend; the backends also publish Prometheus metrics.
`./preview.sh observability` adds Grafana, Loki, Alloy and Prometheus with a
ready-made dashboard at http://127.0.0.1:3001. Grafana + Loki rather than
Elasticsearch + Kibana, because it fits in memory next to the app.

In production the EC2 machine writes the same JSON logs, and a small Grafana
Alloy container ships them, with both backends' metrics, to a Grafana Cloud
free-tier stack (logs labelled `env="production"`; the same dashboard is
imported there). Details in [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md) and
[step 16 of the EC2 guide](deploy/ec2/README.md#step-16-logs-and-metrics-in-grafana-cloud-optional).

## Deployment

The same Docker images run in the preview and in AWS:

- [deploy/ec2/README.md](deploy/ec2/README.md): one EC2 machine with Docker
  Compose, step by step, the cheapest option. Optional steps add HTTPS with
  Caddy and a free Let's Encrypt certificate (17), anonymous visitor
  analytics with Umami Cloud and Hotjar/Contentsquare (18), daily disk
  snapshots (19) and real email through Brevo (20).
- [deploy/aws/README.md](deploy/aws/README.md): ECS Fargate for production.

Continuous deployment: every merge into `main` (already tested on its pull
request) builds the ARM images and deploys them to the EC2 machine through AWS Systems Manager
([.github/workflows/deploy.yml](.github/workflows/deploy.yml); one-time AWS
setup in [step 15 of the EC2 guide](deploy/ec2/README.md#step-15-continuous-deployment-from-github-optional);
how it all fits together in [docs/CI-CD.md](docs/CI-CD.md)).

## Limitations and known gaps

- HTTPS: the EC2 machine serves HTTPS through Caddy with a free Let's Encrypt
  certificate, but on an `sslip.io` hostname (no domain of its own). The
  local preview uses plain HTTP.
- One machine: the EC2 deployment has no high availability. Daily disk
  snapshots (EC2 guide, step 19) are the only backup; a restore loses up to a
  day of data.
- Email: forgotten-password emails go through Brevo from a free mailbox (no
  own domain to authenticate), so some may land in spam.
- Analytics are anonymous but load without a consent banner; a real
  deployment for EU users needs consent (GDPR) before Hotjar/Contentsquare
  records sessions.
- No date-triggered actions: statuses are derived from dates, so nothing
  needs a scheduled job, but there are no expiry reminders or automatic
  renewals ([ARCHITECTURE.md](docs/ARCHITECTURE.md#statuses-come-from-dates-no-scheduled-job)).
- Main backend queries are eventually consistent: a new quote or policy may
  return 404 for a moment.
- Two-way sync: if the same policy is changed in both backends at the same
  moment, the conflict is detected (the message goes to a dead-letter queue)
  but not resolved.
- The simple backend has no idempotency store, audit log or operations
  endpoints (see its [README](prueba/src/simple-backend/README.md)), and no
  date index on its policies table (fine for small data; filtering by status
  scans the table).
- Load testing and publishing from several JVMs at once have not been
  verified.

## AI usage

Claude Code and OpenAI Codex CLI were used under the developer's direction.
[prueba/especificacion/uso-ia.md](prueba/especificacion/uso-ia.md) says who
decided what, how the output was checked and which corrections were made.
