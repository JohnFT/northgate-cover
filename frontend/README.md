# Northgate Cover frontend

Angular with SSR. The SSR server is also the **Backend for Frontend (BFF)**
described in `../backend/docs/adr/0005-angular-ssr-bff.md`:

- The browser only talks to this server. It never calls the Spring backend.
- The browser never receives an access or refresh token. It holds an
  `HttpOnly` session cookie with the BFF.
- The backend authorizes every call. What the UI shows from the user's
  permissions is a hint only.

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
├── app.ts                          composition root: config → clients → modules → routes
├── config/                         env.ts, server.config.ts, security.config.ts, services.config.ts
├── modules/
│   └── authentication/             routes → controller → service → client / repository
│       ├── auth.routes.ts          /api/auth/*
│       ├── auth.controller.ts      HTTP only
│       ├── auth.service.ts         login, logout, active session, single-flight refresh
│       ├── auth.mapper.ts          backend DTOs → Session → SessionView (never tokens)
│       ├── auth.models.ts          Session
│       ├── auth.validation.ts      login body
│       ├── session.repository.ts   interface + in-memory implementation
│       ├── redis-session.repository.ts  Redis, encrypted, hashed keys
│       ├── session-cookie.ts       HttpOnly session id
│       ├── csrf.service.ts         server-issued, session-bound CSRF tokens
│       └── auth.module.ts          wires the module
├── docs/                           openapi.ts, swagger.routes.ts (/api/docs)
├── infrastructure/
│   ├── cache/                      redis.client.ts, distributed-lock.ts (Redis and in-memory)
│   ├── http/                       http-client.ts, http-client.factory.ts
│   └── clients/northgate/          northgate.client.ts (Spring backend API)
├── middlewares/                    authentication, authorization, correlation-id, csrf,
│                                   validation, rate-limit, error, not-found
├── shared/                         errors/, contracts/ (types shared with Angular), constants/, utils/
└── routes/index.ts                 mounts every module under /api
```

A new module (for example `quotations`) gets the same files, is created in
`app.ts` and is mounted in `routes/index.ts`. Its routes use
`authentication.authenticate`, `requirePermissions(...)` and, for mutations,
`authentication.requireCsrf`. Services throw `BffError`; only
`error.middleware.ts` turns errors into HTTP responses.

## Run locally

Prerequisites, from the repository root:

- the backend running on `http://127.0.0.1:8080` and an administrator account
  (see the backend docs);
- Redis: `docker compose up -d redis`. It needs `REDIS_PASSWORD` in `../.env`
  (see `../.env.example`).

```bash
npm install
npm run dev          # http://localhost:4200, Swagger at http://localhost:4200/api/docs
```

`npm run dev` loads `../.env` (`BFF_REDIS_URL`, `BFF_SESSION_SECRET`), and
turns on Swagger and plain-HTTP cookies. Without `BFF_REDIS_URL`, sessions
stay in memory and end when the server restarts.

### Swagger

`/api/docs` (only with `BFF_SWAGGER_ENABLED=true`). To sign in from the page:
run **GET /api/auth/csrf**, then **POST /api/auth/login**. The page copies the
CSRF cookie into `X-XSRF-TOKEN` and the browser keeps the session cookie, so
**GET /api/auth/session** works next. The document is at
`/api/docs/openapi.json` (`src/api/bff/docs/openapi.ts`, written by hand; a
test checks that every documented path exists).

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
| `BFF_BACKEND_URL` | `http://127.0.0.1:8080` | Spring backend (private network) |
| `BFF_PUBLIC_ORIGINS` | `http://localhost:4200,http://localhost:4000` | Origins the site is served from: allowed `Origin` for mutations and allowed SSR hosts |
| `BFF_COOKIE_SECURE` | `true` | `Secure` cookies and the `__Host-` prefix. `false` only for plain-HTTP local development |
| `BFF_SESSION_SECRET` | ephemeral (required when `NODE_ENV=production`) | Base64, at least 32 bytes. Encrypts sessions in Redis and signs CSRF tokens |
| `BFF_REDIS_URL` | unset (in memory) | `redis://:password@host:6379`. Sessions (encrypted) and the refresh lock, shared by every instance |
| `BFF_SWAGGER_ENABLED` | `false` | Swagger UI at `/api/docs`. Local development only |
| `BFF_TRUST_PROXY` | `false` | Express `trust proxy`, for the real client IP behind a proxy |
| `PORT` | `4000` | Port of the built server |

## BFF endpoints (`/api`)

| Method | Path | CSRF | Result |
|---|---|:-:|---|
| GET | `/api/auth/csrf` | | 204; sets `XSRF-TOKEN` |
| POST | `/api/auth/login` | ✔ | 200 `{ user, sessionExpiresAt }`; sets the session cookie |
| POST | `/api/auth/logout` | ✔ | 204; ends the BFF and backend sessions |
| GET | `/api/auth/session` | | 200 `{ user, sessionExpiresAt }` or 401 |

The server issues the CSRF token (cookie `XSRF-TOKEN`, refreshed on every
page load when missing or stale); Angular sends it back in `X-XSRF-TOKEN` on
every POST, PUT, PATCH and DELETE. Mutations require that header and an
`Origin` listed in `BFF_PUBLIC_ORIGINS`. Login is limited to 10 attempts per
minute per client IP, on top of the backend's credential lock.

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
- Next: modules for quotations, policies, risk review, dashboard and operations.
