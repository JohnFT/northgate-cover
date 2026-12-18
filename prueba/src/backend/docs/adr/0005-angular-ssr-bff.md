# ADR 0005: Angular SSR server as Backend for Frontend (token handler)

- **Status:** Accepted (2026-12-17)
- **Date:** 2026-12-17
- **Scope:** new `frontend/` application (Angular with SSR); no backend change required

## Context

The Angular frontend needs, for each page, data composed from several backend
calls plus the user's capabilities: which menus, buttons and actions to show.
Computing that in the browser works, but the browser can alter it. That is
harmless for security, because the backend authorizes every call
(`AuthorizationService.requirePermission`, permissions read from the database
on every request). It still spreads page logic across the client.

The developer chose:

- **Page endpoints:** one endpoint per page that returns everything the page
  needs, instead of generic navigation and `allowedActions` resources.
- **Hosting:** these endpoints live in the **Angular SSR server** (Node/Express),
  which acts as a Backend for Frontend (BFF).
- **Tokens:** the BFF holds the backend tokens. The browser never sees an
  access or refresh token (the token-handler pattern).

Constraints from the existing backend (ADR 0001, `frontend-handoff.md`):

- The access token is a 15-minute RS256 JWT. It carries no permissions, only
  the session (`sid`).
- The refresh token lives in the cookie `northgate_refresh`
  (`Path=/api/auth`). It rotates on every refresh, and **reuse of a consumed
  refresh token revokes the whole session**.
- Login, refresh and logout require the CSRF cookie `XSRF-TOKEN` together with
  the header `X-XSRF-TOKEN`.
- Commands require an `Idempotency-Key` per user intent.

## Decision

### 1. Topology

```
Browser ──► Angular SSR server (public) ──► Spring backend (private network)
             ├─ /api/auth/*       BFF: login, logout, session
             ├─ /api/pages/*      BFF: one GET per page, composed server-side
             ├─ /api/<module>/*   BFF: allow-listed commands
             └─ everything else   static assets and SSR pages
```

- **One Express server, two applications.** `src/api/index.ts` routes `/api/**`
  to the BFF (`src/api/bff`) and everything else to static assets and Angular
  SSR (`src/api/ssr`). The browser's `/api` is the BFF; the backend's own `/api`
  is only reachable from the BFF.
- Only the SSR server is publicly reachable. The backend listens on a private
  network and needs no CORS.
- The browser talks only to its own origin. It never calls the backend.

### 2. Session and token handling

- **Login** (`POST /api/auth/login`). The BFF:
  1. calls `GET /api/auth/csrf` and keeps the `XSRF-TOKEN` cookie;
  2. calls `POST /api/auth/login`, sending that cookie and the
     `X-XSRF-TOKEN` header;
  3. captures `accessToken`, `expiresAt`, `sessionExpiresAt` and the
     `northgate_refresh` cookie from `Set-Cookie`;
  4. calls `GET /api/auth/me` and stores roles and permissions;
  5. creates a BFF session and sets the session cookie.
- **Session cookie:** `__Host-ng_session`, `HttpOnly`, `Secure`, `Path=/`,
  `SameSite=Lax`. Lax lets the cookie arrive on top-level navigation, for
  example from an e-mail link, so SSR renders the page signed in. Mutations
  are protected by section 3. The value is an opaque random id (at least 256
  bits); it is never a token.
- **Session store:** Redis. In-memory storage is acceptable only for a single
  local instance. Tokens are encrypted at rest with AES-GCM, using a key from
  the environment. Each entry's TTL is `sessionExpiresAt`, which never exceeds
  the backend's absolute 30-day limit.
- **Refresh:** done by the BFF before the access token expires (with a margin
  of about 60 s) or after a backend 401. Refresh is **single-flight per
  session** and guarded by a distributed lock (Redis) across BFF instances.
  Two concurrent refreshes with the same refresh token would count as reuse,
  and the backend would revoke the session. After a refresh, `/me` is fetched
  again, so permission changes apply within one access-token lifetime.
- **Logout** (`POST /api/auth/logout`). The BFF calls the backend's `POST /api/auth/logout`
  (CSRF and refresh cookie), deletes the session and clears the cookie. If the
  backend call fails, the session is deleted anyway.
- **Failure:** a refresh that returns 401 deletes the BFF session. The browser
  receives 401 and shows the login page.

### 3. CSRF and request hygiene at the BFF

- Every mutating `/api/**` route requires a CSRF token. The BFF uses the
  double-submit pattern with an HMAC-signed `XSRF-TOKEN` cookie bound to the
  session, and Angular's `withXsrfConfiguration` sends it back. The BFF also
  checks that `Origin` (or `Referer`) is its own origin.
- The BFF never forwards the browser's `Cookie` or `Authorization` headers to
  the backend. It sets `Authorization: Bearer <session access token>` itself.
- The command routes (`/api/<module>/*`) are an **allow-list** of method and path pairs
  (the seven business commands and the operations endpoints). Anything else
  returns 404.

### 4. Page endpoints

- `GET /api/pages/<page>` composes backend calls in parallel. It returns one
  view model with the data, the menu and the available actions.
- **Navigation** is derived from the permissions stored in the session. Role
  names are never used.
- **Action availability** combines permissions with resource state. To avoid
  two copies of the business rules (Java and TypeScript), the target is for
  the backend read views to expose `allowedActions`, which the BFF passes
  through (follow-up, section 7). Until then, the BFF computes them in **one
  module per aggregate**, covered by contract tests against the backend.
- These view models are **UI hints only**. The backend remains the only
  authority (403 / 409).

### 5. SSR rendering

- Server-side rendering calls the backend directly with the session's access
  token, never through HTTP to itself.
- **Tokens must never reach the HTML.** Data moves to the client through
  `TransferState` with view models only. A test asserts that rendered pages
  contain no `eyJ` (JWT) prefix and no refresh cookie value.
- Pages for a signed-in user are rendered per request and are never cached by
  a CDN (`Cache-Control: private, no-store`).

### 6. Cross-cutting headers

| Header | Rule |
|---|---|
| `Idempotency-Key` | Generated in the browser per user intent (`crypto.randomUUID()`). The BFF forwards it unchanged and **never** generates or replaces it. |
| `X-Correlation-ID` | The BFF accepts a valid UUID or generates one, logs it, forwards it to the backend and returns it to the browser. |
| Problem Details | Backend errors (`code`, `correlationId`) are passed through unchanged. |
| `X-Forwarded-For` | Not trusted by the backend. Rate limiting of `/api/auth/login` per client IP is done at the BFF. |

### 7. Follow-up work in the backend (optional, separate decision)

- `allowedActions` on `QuoteView`, `PolicySummary` and `PolicyDetails`,
  computed by the backend from the user's permissions and the projected state.
- Restrict the backend's public exposure in deployment: network policy, and
  Swagger UI stays disabled.

## Consequences

**Positive**

- No token is ever readable by browser JavaScript or extensions. This
  mitigates token theft through XSS.
- SSR renders authenticated pages with data. A page needs one browser
  request.
- The backend API is unchanged and is no longer public.

**Negative**

- A new stateful runtime: Redis, session encryption key, BFF deployment and
  monitoring.
- The BFF must implement refresh single-flight correctly, or users are logged
  out by reuse detection.
- Page view models couple the BFF to screen layouts. That is accepted: the
  BFF belongs to the frontend and changes with it.
- Until `allowedActions` exists in the backend, action rules are duplicated
  in TypeScript.

## Alternatives considered

- **Tokens in the browser, BFF forwards the Bearer (option A).** Simpler, but
  SSR cannot render authenticated data, because neither the in-memory token
  nor the `/api/auth` cookie reaches page requests. It also keeps tokens
  exposed to XSS.
- **Page endpoints in the Spring backend.** Couples the domain service to
  screen layouts. Rejected by the developer.
- **Separate BFF service (Spring or Node) apart from SSR.** One more
  deployable, with no benefit while the SSR server can host it.

## Testing

- Login, refresh, logout and expiry flows against a real backend (Testcontainers
  or compose).
- **Concurrent refresh:** N parallel requests with an expired access token
  produce exactly one backend refresh, and the session survives.
- CSRF: a mutation without the token, or with a foreign `Origin`, is
  rejected.
- Allow-list: non-listed paths return 404. Browser `Authorization` and `Cookie`
  headers are not forwarded.
- SSR output contains no tokens.
- `Idempotency-Key` is passed through unchanged on retries.

## Implementation status (2026-12-17)

Code: `frontend/src/api/` (see `frontend/README.md`).

- **Done:**
  - Token handler (`/api/auth/*`), signed and session-bound CSRF, and SSR with the user only.
  - **Redis** (`BFF_REDIS_URL`), with in-memory storage when unset:
    - `RedisSessionRepository`: AES-GCM bound to the session id, SHA-256 keys, TTL equal to the backend session.
    - `RedisLock` for single-flight refresh across instances: `SET NX PX` with an owner token, released by a compare-and-delete script. The session is re-read under the lock.
  - Redis failures return 503 `SESSION_STORE_UNAVAILABLE`.
  - Swagger UI at `/api/docs` (`BFF_SWAGGER_ENABLED`, off by default).
- **Local Redis:** `docker compose up -d redis`, password-protected, bound to `127.0.0.1`, without persistence.
- **Tests:** Testcontainers. Two instances that share Redis produce exactly one backend refresh, and the test fails without the shared lock.
