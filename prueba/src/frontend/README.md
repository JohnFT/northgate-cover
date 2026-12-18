# Northgate Cover frontend

Angular with SSR. The SSR server is also the **Backend for Frontend (BFF)**
described in `../backend/docs/adr/0005-angular-ssr-bff.md`:

- The browser only talks to this server. It never calls the Spring backend.
- The browser never receives an access or refresh token. It holds an
  `HttpOnly` session cookie with the BFF.
- The backend authorizes every call. What the UI shows from the user's
  permissions is a hint only.

**Where this fits.** This is the only public entry point of the system. It
calls one of the two backends (the main one or the simple one, chosen with
`BFF_BACKEND`), which serve the same contract. The whole picture is in
[docs/ARCHITECTURE.md](../../../docs/ARCHITECTURE.md).

## Structure

One Express server, two applications. `src/api/index.ts` configures the routes (`createApi`); `src/server.ts` only starts the server:

| Path | Goes to |
|---|---|
| `/api/**` | BFF (`src/api/bff/`) |
| anything else | static assets, then Angular SSR (`src/api/ssr/ssr.handler.ts`) |

```
src/api/
├── index.ts                     createApi(): /api → bff, the rest → static + ssr
├── ssr/ssr.handler.ts             renders Angular (user in REQUEST_CONTEXT, never tokens)
└── bff/                         the BFF, detailed below

src/api/bff/
├── index.ts               createBff(): infrastructure, then each module, then the /api router:
│                          correlation id → no-store → cookies → CSRF → JSON → /auth, /content → /quotes, /policies, /operations
│                          (authenticate) → /docs → 404 → errors
├── core/
│   ├── config.ts          environment variables → BffConfig
│   ├── middlewares.ts     correlationId, noStore, parse/validateBody (Zod), rateLimitPerClient, notFound, errorHandler
│   ├── schemas.ts         Zod building blocks: text, uuid, idParam, idempotencyKeyHeader, isoDate, queryParam…
│   ├── http-client.ts     fetch to the backend (timeout, correlation id, errors → BffError); get/post as the caller
│   ├── redis.ts           Redis connection and the refresh lock (Redis or in memory)
│   ├── backend-api.ts     generated: the backend's types from its OpenAPI (npm run api:generate)
│   └── docs.ts            Swagger UI and the OpenAPI document built from the modules' *.openapi.ts
├── shared/                errors.ts (BffError), caller.ts, encryption.ts, constants.ts
├── auth/
│   ├── index.ts           createAuthModule(): router, guards, controller for SSR
│   ├── auth.routes.ts     /api/auth: csrf, login, logout, session, change-password
│   ├── controllers/       auth.controller.ts: cookies and status codes; currentUser() for SSR
│   ├── services/          auth.service.ts: login, logout, change password, single-flight refresh
│   ├── repositories/      auth.repository.ts (backend /api/auth), session.repository.ts (memory or Redis)
│   ├── middlewares/       auth.middlewares.ts (csrfProtection, authenticate, requirePermissions, callerOf),
│   │                      auth.cookies.ts (session cookie, session-bound CSRF tokens)
│   ├── validators/        auth.validation.ts (Zod: loginBody, changePasswordBody)
│   ├── docs/              auth.openapi.ts
│   └── tests/
├── content/
│   ├── index.ts           createContentModule(): router; localeOf and pageContent for SSR
│   ├── content.routes.ts  /api/content/pages/:page (public)
│   ├── catalogs/          en.ts, es.ts: every text of every page (typed by shared/contracts/content-catalog.contract.ts)
│   ├── services/          content.service.ts: language (query, cookie, Accept-Language), formats, page permissions
│   ├── controllers/  validators/  docs/  tests/
├── quotes/
│   ├── index.ts           createQuotesModule(): router, service for other modules, OpenAPI
│   ├── quotes.routes.ts   /api/quotes: search, get, create, approve, reject, issue
│   ├── controllers/  services/  repositories/  (backend calls and DTO → contract mapping)
│   ├── validators/   docs/      tests/
├── policies/              same shape. /api/policies: search, get, movements, endorse, cancel, withdraw
├── operations/            same shape. /api/operations: outbox status, failed, replay; stalled, checkpoints, rebuild
├── users/                 same shape. /api/users: role catalog, create user
└── testing/               fake backend, browser, test config (tests only)
```

Every module has the same shape. Only two files at its root: `index.ts`
(wiring only, no logic) and `<module>.routes.ts` (the module's endpoints at a
glance). Everything else is in a folder: `validators/`, `docs/` (OpenAPI),
`tests/`, and the layers. The layers go in four folders, created only when they hold a file:

| Layer | Does | Never |
|---|---|---|
| `controllers/` | reads the validated request, calls the service, writes the response | calls the backend |
| `services/` | use cases: orchestrates repositories, aggregates for a page | imports Express or touches `req`/`res` |
| `repositories/` | talks to the outside (backend, Redis), maps DTOs to `shared/contracts` | business decisions |
| `middlewares/` | guards of the module | endpoint logic |

Dependencies go one way: routes → middlewares/controllers → services →
repositories → core. A module imports another only through its `index.ts`
(for example `callerOf` and `AuthGuards` from `auth`). No interfaces for
repositories unless there are two implementations (`SessionRepository`).
Validators are Zod schemas, one per input: `createQuoteBody`,
`quoteSearchQuery`, `quoteIdParam`; the ones every module shares (`idParam`,
`idempotencyKeyHeader`) are in `core/schemas.ts`. Each one
`satisfies z.ZodType<Contract>`, so it cannot drift from `src/shared/contracts`.
Repositories type the backend's responses with `core/backend-api.ts`, which
`npm run api:generate` writes from `../backend/docs/api/openapi.json`; never edit
it by hand. After the backend's `./gradlew exportOpenApi`, regenerate it;
`npm run api:check` fails when it is out of date.
Bodies are parsed by `validateBody(schema)` in the routes; path, query and
headers by `parse(schema, value)` in the controller. An invalid input is a 400
`VALIDATION_ERROR` naming every invalid field; the backend still validates.

Middleware goes at the widest scope where its rule is the same:

| Scope | Where | Middleware |
|---|---|---|
| All of `/api` | `bff/index.ts` | correlation id, no-store, cookies, `csrfProtection` (every POST/PUT/PATCH/DELETE), JSON, 404, errors |
| One module | its mount in `bff/index.ts` | `authenticate` (`.use('/quotes', authenticate, quotes.router)`) |
| One endpoint | `<module>.routes.ts` | `requirePermissions(...)`, `validateBody(...)`, the login rate limit |

So a new route is protected against CSRF, and a new private module's routes
require a session, without anyone remembering to add it. Services throw
`BffError`; only `errorHandler` turns errors into HTTP responses.

The contracts between the BFF and Angular live in `src/shared/contracts/`
(imported as `@shared/contracts/...`):
both sides import them, and they import nothing of either. `npm run lint`
enforces these rules (`eslint.config.mjs`): Angular never imports `src/api`,
a module reaches another only through its `index.ts`, controllers do not
call repositories, and repositories do not import services, the HTTP layer
or Express. Type-only imports across layers are allowed.

## Run locally

Prerequisites, from the repository root:

- the backend running on `http://127.0.0.1:8080` and an administrator account
  (see the backend docs);
- Redis: `docker compose up -d redis`. It needs `REDIS_PASSWORD` in `../../../.env`
  (see `../../../.env.example`).

```bash
npm install
npm run dev          # http://localhost:4200, Swagger at http://localhost:4200/api/docs
```

`npm run dev` loads `../../../.env` (`BFF_REDIS_URL`, `BFF_SESSION_SECRET`), and
turns on Swagger and plain-HTTP cookies. Without `BFF_REDIS_URL`, sessions
stay in memory and end when the server restarts.

### Swagger

`/api/docs` (only with `BFF_SWAGGER_ENABLED=true`). To sign in from the page:
run **GET /api/auth/csrf**, then **POST /api/auth/login**. The page copies the
CSRF cookie into `X-XSRF-TOKEN` and the browser keeps the session cookie, so
**GET /api/auth/session** works next. The document is at
`/api/docs/openapi.json` (`src/api/bff/core/docs.ts` plus each module's
`*.openapi.ts`, written by hand; a test checks that every documented
path exists and every `$ref` resolves).

Production-like build:

```bash
npm run build
BFF_PUBLIC_ORIGINS=https://app.example.com NODE_ENV=production npm run serve:ssr:frontend   # port 4000 (PORT)
```

The built server loads `swagger-ui-express` and `swagger-ui-dist` from
`node_modules` at runtime (`externalDependencies` in `angular.json`).

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `BFF_BACKEND` | `current` | Backend the BFF calls: `current` or `simple` (both serve the same API) |
| `BFF_BACKEND_URL` | `http://127.0.0.1:8080` | Main Spring backend (private network) |
| `BFF_SIMPLE_BACKEND_URL` | `http://127.0.0.1:8081` | Simple Spring backend (`prueba/src/simple-backend`) |
| `BFF_PUBLIC_ORIGINS` | `http://localhost:4200,http://localhost:4000` | Origins the site is served from: allowed `Origin` for mutations and allowed SSR hosts |
| `BFF_COOKIE_SECURE` | `true` | `Secure` cookies and the `__Host-` prefix. `false` only for plain-HTTP local development |
| `BFF_SESSION_SECRET` | ephemeral (required when `NODE_ENV=production`) | Base64, at least 32 bytes. Encrypts sessions in Redis and signs CSRF tokens |
| `BFF_REDIS_URL` | unset (in memory) | `redis://:password@host:6379`. Sessions (encrypted) and the refresh lock, shared by every instance |
| `BFF_SWAGGER_ENABLED` | `false` | Swagger UI at `/api/docs`. Local development only |
| `BFF_TRUST_PROXY` | `false` | Express `trust proxy`, for the real client IP behind a proxy |
| `BFF_SERVICE_KEY` | unset (forgotten passwords answer 503) | Shared secret with the backend (same variable there) to issue temporary passwords |
| `BFF_SMTP_URL` | unset: emails are printed to the console (required when `NODE_ENV=production`) | `smtp://127.0.0.1:1025` for Mailpit (`docker compose up mailpit`, inbox at http://localhost:8025) |
| `BFF_MAIL_FROM` | `Northgate Cover <no-reply@northgate.local>` | Sender of the emails |
| `BFF_DEFAULT_LOCALE` | `es` | Page language when the browser asks for none served (`es`, `en`) |
| `BFF_CURRENCY` | `EUR` | Currency of new quotations; must match the backend market |
| `PORT` | `4000` | Port of the built server |

### API version

Angular sends `X-API-Version: v1` on every call to the BFF (an interceptor). The
BFF calls the backend's `/api/{version}/...` with it (`v1` when the header is
absent, as in server renders) and answers 400 to a version it does not serve.

## BFF endpoints (`/api`)

| Method | Path | CSRF | Result |
|---|---|:-:|---|
| GET | `/api/auth/csrf` | | 204; sets `XSRF-TOKEN`. Angular calls it once at startup; login and logout responses renew the cookie |
| POST | `/api/auth/login` | ✔ | `{ username, password }`, username or email. 200 `{ user, sessionExpiresAt }`; sets the session cookie. With a temporary password `user.passwordChangeRequired` is true and everything but `/session`, `/change-password` and `/logout` answers 403 `PASSWORD_CHANGE_REQUIRED` |
| POST | `/api/auth/forgot-password` | ✔ | `{ login }`, username or email. Always 202, at once (the work runs in the background, so neither the answer nor its timing reveals the account; failures are logged). If the account exists and has an email, the BFF generates a temporary password, the backend stores it (30 min; the current password keeps working) and the BFF emails it. Limited like login |
| POST | `/api/auth/logout` | ✔ | 204; ends the BFF and backend sessions |
| GET | `/api/auth/session` | | 200 `{ user, sessionExpiresAt }` or 401 |
| POST | `/api/auth/change-password` | ✔ | Session, `{ currentPassword, newPassword }`. 204: the backend ends every session of the user, the cookie is cleared, sign in again. 400 `INVALID_PASSWORD`, `PASSWORD_POLICY_VIOLATION`, `PASSWORD_REUSE_NOT_ALLOWED`; limited like login |
| GET | `/api/content/pages/{page}` | | Public. The page's texts in the language (`?locale=`, then the `ng-locale` cookie, then `Accept-Language`), the formats (`es-ES`/`en-GB`, currency, UTC) and which page actions the user's permissions allow (all false signed out) |
| GET | `/api/quotes` | | `QUOTE_READ`. 200 page of quotes; query `status`, `reviewStatus`, `businessType`, `businessName`, `page`, `size` (1–100) |
| GET | `/api/quotes/{id}` | | `QUOTE_READ`. 200 quote, or 404 while not yet projected |
| GET | `/api/quotes/markets` | | `QUOTE_CREATE`. 200 active markets and their limits |
| POST | `/api/quotes/simulations` | ✔ | `QUOTE_CREATE`, `{ businessType, insuredValues, currency }`. 200 premium for each value (no record) |
| POST | `/api/quotes` | ✔ | `QUOTE_CREATE`, `Idempotency-Key`. 201 `{ quoteId, aggregateVersion }` and `Location` |
| POST | `/api/quotes/{id}/approve` | ✔ | `QUOTE_APPROVE`, `Idempotency-Key`, `{ reason }`. 200 `{ quoteId, aggregateVersion }` |
| POST | `/api/quotes/{id}/reject` | ✔ | `QUOTE_REJECT`, `Idempotency-Key`, `{ reason }`. 200 `{ quoteId, aggregateVersion }` |
| POST | `/api/quotes/{id}/issue` | ✔ | `POLICY_ISSUE`, `Idempotency-Key`, `{ reason }`. 201 `{ policyId, aggregateVersion }` |
| GET | `/api/policies` | | `POLICY_READ`. 200 page of policies; query `status` (ACTIVE = in force), `policyNumber`, `businessName`, `businessType`, `quoteId`, `asOf`, `page`, `size` |
| GET | `/api/policies/{id}` | | `POLICY_READ`. 200 `{ summary, versions, latestCancellation, … }` for `asOf`, or 404 while not yet projected |
| GET | `/api/policies/{id}/movements` | | `POLICY_READ`. 200 page of premium movements (ledger order); `page`, `size` |
| POST | `/api/policies/{id}/endorsements/simulation` | ✔ | `POLICY_ENDORSE`, `{ insuredValue, effectiveDate }`. 200 impact and rating breakdown, nothing recorded |
| POST | `/api/policies/{id}/endorsements` | ✔ | `POLICY_ENDORSE`, `Idempotency-Key`, `{ insuredValue, effectiveDate, reason }`. 201 and `Location` |
| POST | `/api/policies/{id}/endorsements/{version}/withdraw` | ✔ | `POLICY_ENDORSE`, `Idempotency-Key`, `{ reason }`. 200; withdraws a pending endorsement (409 `ENDORSEMENT_ALREADY_SCHEDULED` blocks a second one while it is pending) |
| POST | `/api/policies/{id}/cancel/simulation` | ✔ | `POLICY_CANCEL`, `{ effectiveDate }`. 200 refund preview, nothing recorded |
| POST | `/api/policies/{id}/cancel` | ✔ | `POLICY_CANCEL`, `Idempotency-Key`, `{ effectiveDate, reason }`. 200 with the refund |
| POST | `/api/policies/{id}/cancellation/withdraw` | ✔ | `POLICY_WITHDRAW_CANCELLATION`, `Idempotency-Key`, `{ reason }`. 200 with the reversal |
| GET | `/api/markets` | | `MARKET_MANAGE`. 200 markets with their versions and validity periods |
| POST | `/api/markets/versions` | ✔ | `MARKET_MANAGE`. New market version (rates, limits, thresholds) |
| POST | `/api/markets/periods` | ✔ | `MARKET_MANAGE`. Schedule a version for a period |
| POST | `/api/markets/periods/{id}/end` | ✔ | `MARKET_MANAGE`. End a period on a date |
| DELETE | `/api/markets/periods/{id}` | ✔ | `MARKET_MANAGE`. Remove a period that has not started |
| GET | `/api/operations/outbox` | | `OUTBOX_READ`. 200 counts by status |
| GET | `/api/operations/outbox/failed` | | `OUTBOX_READ`. 200 FAILED messages (never the payload); `limit` 1–200 |
| POST | `/api/operations/outbox/{eventId}/replay` | ✔ | `OUTBOX_REPLAY`, `{ reason }`. 200, or 409 when no longer FAILED |
| GET | `/api/operations/projections/stalled` | | `PROJECTION_ADMINISTER`. 200 stalled aggregates; `limit` 1–500 |
| GET | `/api/operations/projections/checkpoints/{aggregateId}` | | `PROJECTION_ADMINISTER`. 200 checkpoints |
| POST | `/api/operations/projections/rebuild` | ✔ | `PROJECTION_ADMINISTER`, `{ reason }`. **Destructive**, synchronous (the BFF waits up to 15 min). 200 report, 409 if one is running |
| GET | `/api/users/roles` | | `ROLE_ASSIGN`. 200 every role and its permissions |
| POST | `/api/users` | ✔ | `USER_CREATE`, `CREDENTIALS_CREATE`, `ROLE_ASSIGN`; `{ username, email, firstName, lastName, idType (CC, CE, TI, PASSPORT), idNumber, role }`, one role. 201; 409 `USER_ALREADY_EXISTS` (username, email or document number in use, not said which). The document number is the initial password (72 h), changed at first sign-in |

The server issues the CSRF token (cookie `XSRF-TOKEN`, refreshed on every
page load when missing or stale); Angular sends it back in `X-XSRF-TOKEN` on
every POST, PUT, PATCH and DELETE. Mutations require that header and an
`Origin` listed in `BFF_PUBLIC_ORIGINS`. Login is limited to 10 attempts per
minute per client IP, on top of the backend's credential lock.

Quote, policy and user commands need an `Idempotency-Key` header (a UUID).
Operations do not: a replay of a message that is no longer FAILED is a 409,
and one rebuild runs at a time. The browser picks
it once per command and reuses it unchanged on a retry; the BFF forwards it,
so the backend replays the stored response instead of running the command
twice. Permissions are checked against the session (they are re-read on every
refresh), and the backend authorizes every call again. Backend 4xx Problem
Details (404, 409...) reach the browser unchanged.

## Pages

Angular holds no texts. Each page asks the BFF for its content with
`injectPageContent(page)` (TanStack Query, `src/app/core/content/`): in the
server render the query calls the BFF in process (`REQUEST_CONTEXT.content`),
and TanStack hands the result to the browser through `TransferState`, so the
browser renders the same texts without asking again. The query is keyed by
page, language and user; changing the language (`LocaleService`, cookie
`ng-locale`, `<html lang>`) fetches the new texts and keeps the old ones on
screen meanwhile. Pages format money, counts and dates with the `money`,
`count` and `day` pipes and fill `{placeholders}` with `fill`.

What a page offers (buttons, links, sections) follows `content.permissions`,
computed by the BFF from the session (`PAGE_PERMISSIONS` in
`shared/contracts/content.contract.ts`). Route guards and the loads that start
before the content arrives still read the session. The backend authorizes
every call regardless.

Styles are Tailwind CSS 4 (`src/styles.css`, PostCSS in `.postcssrc.json`):
utilities in the templates, theme colors as CSS variables that follow the
shell's light, dark or system theme (`bg-surface`, `text-ink`, `border-line`,
`text-muted`, `bg-soft`, and the `dark:` variant), and a few shared classes
(`btn`, `input`, `field`, `card`, `chip`, `alert`, `notice`, `skeleton`,
`data-table`).

## Tests

```bash
npm run test:bff   # BFF (Node), against a fake backend; Redis tests use Testcontainers
npm test           # Angular components
```

The Redis tests start a throwaway container and need Docker. With Colima:

```bash
DOCKER_HOST=unix://$HOME/.colima/default/docker.sock \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock npm run test:bff
```

Without Docker the run fails (it never skips silently).

## Status

- Done: login, logout, session, single-flight refresh across instances (Redis
  lock), sessions in Redis (encrypted), CSRF, SSR with the user (no tokens in
  the HTML), auth and permission guards, Swagger.
- Done: BFF modules for quotations (risk review is approve/reject), policies
  and operations, against every business endpoint of the backend.
- Done: Angular pages for sign-in, password recovery and change, dashboard,
  quotations, risk review, policies and records, with texts, formats and
  permissions from the BFF in Spanish and English, styled with Tailwind.
- Done: policy detail, endorse, cancel, withdraw (endorsement and
  cancellation), result screens and movements, with every amount from the
  backend's simulation endpoints; markets administration; user creation.
- Next: the workspace data could move to TanStack Query like the page content.
