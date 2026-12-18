# Angular integration handoff (Phase 6.27)

- **Audience:** the Angular team.
- **Status:** backend ready for integration (see `final-report.md`).
- **Contract source of truth:** `docs/api/openapi.json` / `docs/api/openapi.yaml`. Both are generated from
  the running application by `OpenApiDocumentationTest`.
- Everything below was checked against the code on 2026-12-17. Where this document and the OpenAPI file
  differ, the OpenAPI file wins; please report the difference.

## Contents

1. Origin, proxy and environments
2. Authentication, refresh and CSRF
3. Endpoint inventory with permissions
4. Commands and idempotency
5. Queries: pagination, filtering and sorting
6. Projection synchronization (eventual consistency)
7. Statuses and movement types
8. Money, currency and dates
9. Errors
10. Administrative operations
11. Frontend capability matrix (ADMIN, AGENT, RISK_ANALYST)
12. Dashboard support: what existing APIs can and cannot power
13. Swagger UI, OpenAPI export and TypeScript client generation
14. Business rules the UI should anticipate
15. Not available: do not build against these
16. DTO reference (generated from the OpenAPI document)

---

## 1. Origin, proxy and environments

The backend has **no CORS configuration, on purpose**. The cookies are `SameSite=Strict`, and the refresh
token must never be reachable cross-site. The SPA must call the API on the **same origin**.

- **Development:** use the Angular dev-server proxy (`proxy.conf.json`, referenced from `angular.json` →
  `serve.options.proxyConfig`):

  ```json
  { "/api": { "target": "http://localhost:8080", "secure": false } }
  ```

- **Deployment:** the reverse proxy or CDN serves the SPA and forwards `/api/*` to the backend.
- **Plain-HTTP local development:** the refresh cookie is `Secure` by default, and browsers drop Secure cookies
  over `http://` except on `localhost` in most browsers. Set `AUTH_COOKIE_SECURE=false` on a local backend only
  if your browser drops the cookie. Never set it elsewhere.

## 2. Authentication, refresh and CSRF

### Tokens and cookies

| Item | Where | Lifetime | JavaScript access |
|---|---|---|---|
| Access token (JWT) | Login or refresh **response body** (`accessToken`) | 15 min (`expiresIn` seconds, `expiresAt`) | Yes. **Keep it in memory only.** |
| Refresh token | Cookie `northgate_refresh`: HttpOnly, Secure, SameSite=Strict, `Path=/api/auth` | 7 days, rotated on every refresh. The session ends at the latest after 30 days (`sessionExpiresAt`). | **No**, by design |
| CSRF token | Cookie `XSRF-TOKEN`: readable, SameSite=Strict, `Path=/` | Per session | Yes. Angular copies it into the `X-XSRF-TOKEN` header. |

### Flow

| Step | Request | Result |
|---|---|---|
| 1. CSRF bootstrap | `GET /api/auth/csrf` | 204; sets `XSRF-TOKEN` |
| 2. Login | `POST /api/auth/login` `{username, password}` + header `X-XSRF-TOKEN` | 200 `LoginResponse`; sets `northgate_refresh` |
| 3. Call APIs | `Authorization: Bearer <accessToken>` on every other `/api/**` call | Business responses |
| 4. Profile | `GET /api/auth/me` | 200 `CurrentUserResponse` (`roles[]`, `permissions[]`) |
| 5. Refresh | `POST /api/auth/refresh` + `X-XSRF-TOKEN`; the browser sends the cookie | 200 `RefreshTokenResponse`; cookie rotated |
| 6. Logout | `POST /api/auth/logout` + `X-XSRF-TOKEN` | 204; cookie cleared (`Max-Age=0`); session revoked |
| Change password | `POST /api/auth/change-password` `{currentPassword, newPassword}` + Bearer | 204 |

CSRF applies **only** to `POST /api/auth/login`, `/refresh` and `/logout`, the cookie-authenticated
endpoints. Bearer-authenticated business endpoints do not need the CSRF header; sending it is harmless.

### Angular implementation notes

- **CSRF header.** Use `provideHttpClient(withXsrfConfiguration({cookieName: 'XSRF-TOKEN', headerName:
  'X-XSRF-TOKEN'}))`. Angular adds the header to mutating, same-origin, relative-URL requests. Call
  `GET /api/auth/csrf` at startup and again after logout.
- **Token storage.** Keep the access token in a service field only, never in localStorage or sessionStorage.
  On page reload, call `POST /api/auth/refresh` to get a new access token. If it returns 401, show login.
- **Interceptor.** Use one interceptor:
  - add the Bearer header;
  - on a 401 from a business endpoint, refresh **once** and retry the original request;
  - share a single in-flight refresh across concurrent requests;
  - never retry a 401 from `/api/auth/refresh` itself: clear state and go to login.
- **Refresh failures are always a generic 401 `AUTHENTICATION_FAILED`.** This covers an expired or revoked
  session, a missing cookie, and a reused (stolen) refresh token. On reuse, the server revokes the whole
  session.
- **Login failures are always a generic 401 `AUTHENTICATION_FAILED`.** This covers an unknown user, a wrong
  password and locked credentials. After 5 failed attempts the credentials lock for 15 minutes, and the
  response stays the same generic 401. The UI cannot and should not tell these cases apart. Show "Invalid
  username or password, or the account is temporarily locked."
- **Password rules:** 8–128 characters (server-enforced). Rejections:
  - 400 `PASSWORD_POLICY_VIOLATION`;
  - 400 `PASSWORD_REUSE_NOT_ALLOWED`;
  - 400 `INVALID_PASSWORD` (wrong current password).
- `/me` permissions are for **UI visibility only**. The server authorizes every call.

## 3. Endpoint inventory with permissions

Legend:

- **Auth:** `—` = public, `B` = Bearer access token, `C` = refresh cookie.
- **CSRF:** `X-XSRF-TOKEN` header required.
- **Idem.:** `Idempotency-Key` header required (section 4).
- **Roles:** derived from `Role.java`; ADMIN has every permission.

### Authentication

| Method | Path | Auth | CSRF | Permission | Request | Success |
|---|---|---|---|---|---|---|
| GET | `/api/auth/csrf` | — | | — | — | 204 |
| POST | `/api/auth/login` | — | ✔ | — | `LoginRequest` | 200 `LoginResponse` |
| POST | `/api/auth/refresh` | C | ✔ | — | — | 200 `RefreshTokenResponse` |
| POST | `/api/auth/logout` | C | ✔ | — | — | 204 |
| GET | `/api/auth/me` | B | | any authenticated | — | 200 `CurrentUserResponse` |
| POST | `/api/auth/change-password` | B | | any authenticated | `ChangePasswordRequest` | 204 |

### Quotations

| Method | Path | Idem. | Permission | Roles | Request | Success |
|---|---|---|---|---|---|---|
| GET | `/api/quotes/markets` | | QUOTE_CREATE | ADMIN, AGENT, RISK_ANALYST | — | 200 `Markets` |
| POST | `/api/quotes/simulations` | | QUOTE_CREATE | ADMIN, AGENT, RISK_ANALYST | `QuoteSimulationRequest` | 200 `QuoteSimulation` |
| POST | `/api/quotes` | ✔ | QUOTE_CREATE | ADMIN, AGENT, RISK_ANALYST | `CreateQuoteRequest` | 201 `CreateQuoteResponse` + `Location` |
| GET | `/api/quotes` | | QUOTE_READ | ADMIN, AGENT, RISK_ANALYST | query params (section 5) | 200 `PageResponseQuoteView` |
| GET | `/api/quotes/{id}` | | QUOTE_READ | ADMIN, AGENT, RISK_ANALYST | — | 200 `QuoteView` |
| POST | `/api/quotes/{id}/approve` | ✔ | QUOTE_APPROVE | ADMIN, RISK_ANALYST | `ApproveQuoteRequest` | 200 `ApproveQuoteResponse` |
| POST | `/api/quotes/{id}/reject` | ✔ | QUOTE_REJECT | ADMIN, RISK_ANALYST | `RejectQuoteRequest` | 200 `RejectQuoteResponse` |

### Policies

| Method | Path | Idem. | Permission | Roles | Request | Success |
|---|---|---|---|---|---|---|
| POST | `/api/quotes/{id}/issue` | ✔ | POLICY_ISSUE | ADMIN, AGENT | `IssuePolicyRequest` | 201 `IssuePolicyResponse` + `Location` |
| GET | `/api/policies` | | POLICY_READ | ADMIN, AGENT, RISK_ANALYST | query params (section 5) | 200 `PageResponsePolicySummary` |
| GET | `/api/policies/{id}?asOf=` | | POLICY_READ | ADMIN, AGENT, RISK_ANALYST | — | 200 `PolicyDetails` |
| GET | `/api/policies/{id}/movements` | | POLICY_READ | ADMIN, AGENT, RISK_ANALYST | `page`, `size` | 200 `PageResponsePremiumMovement` |
| POST | `/api/policies/{id}/endorsements` | ✔ | POLICY_ENDORSE | ADMIN, AGENT | `EndorsePolicyRequest` | 201 `EndorsePolicyResponse` + `Location` |
| POST | `/api/policies/{id}/cancel` | ✔ | POLICY_CANCEL | ADMIN, AGENT | `CancelPolicyRequest` | 200 `CancelPolicyResponse` |
| POST | `/api/policies/{id}/cancellation/withdraw` | ✔ | POLICY_WITHDRAW_CANCELLATION | ADMIN, AGENT | `WithdrawCancellationRequest` | 200 `WithdrawCancellationResponse` |
| POST | `/api/policies/{id}/endorsements/{versionNumber}/withdraw` | ✔ | POLICY_ENDORSE | ADMIN, AGENT | `WithdrawEndorsementRequest` | 200 `WithdrawEndorsementResponse` |

### Operations (ADMIN only)

| Method | Path | Permission | Request | Success |
|---|---|---|---|---|
| GET | `/api/operations/outbox` | OUTBOX_READ | — | 200 `OutboxStatusSummary` |
| GET | `/api/operations/outbox/failed?limit=50` | OUTBOX_READ | `limit` 1–200 | 200 `OutboxMessageSummary[]` |
| POST | `/api/operations/outbox/{eventId}/replay` | OUTBOX_REPLAY | `OperationReasonRequest` | 200 `OutboxReplayResult` |
| GET | `/api/operations/projections/stalled?limit=` | PROJECTION_ADMINISTER | `limit` 1–500 | 200 `StalledAggregateSummary[]` |
| GET | `/api/operations/projections/checkpoints/{aggregateId}` | PROJECTION_ADMINISTER | — | 200 `ProjectionCheckpointSummary[]` |
| POST | `/api/operations/projections/rebuild` | PROJECTION_ADMINISTER | `OperationReasonRequest` | 200 `RebuildReport` |

Every business and operations endpoint can also return:

- 401 `AUTHENTICATION_FAILED` (missing or expired token: refresh and retry);
- 403 `ACCESS_DENIED` (missing permission);
- 400 `VALIDATION_ERROR` or `INVALID_REQUEST`.

## 4. Commands and idempotency

All seven business commands require an `Idempotency-Key` header containing a UUID:

- create, approve and reject quote;
- issue;
- endorse;
- cancel;
- withdraw.

- **One key per user intent.** Generate it with `crypto.randomUUID()` when the user submits the form. Reuse it
  unchanged for every retry of that submission: timeouts, network errors, a double click.
- **Replays.** A replay returns the **byte-identical** original response, with header
  `Idempotency-Replayed: true`. Authorization is re-checked on every replay.
- **Key reused for different data.** The same key with a different body or target returns 409
  `IDEMPOTENCY_CONFLICT`. This is a client bug; a new intent needs a new key.
- **Missing or malformed key.** Returns 400 `INVALID_REQUEST`.
- **Response content.** Command responses carry the ids and the resulting `aggregateVersion` (section 6).
  Creations (quote, issue, endorsement) return 201 with a `Location` header.
- The **operations** POSTs (replay, rebuild) do not use idempotency keys. Replay is naturally idempotent
  (409 on repeat). Rebuild is guarded by a confirmation dialog in the UI and by a single-run lock on the server.

## 5. Queries: pagination, filtering and sorting

### Pagination (all lists)

| Parameter | Default | Rules |
|---|---|---|
| `page` | 0 | Zero-based, ≥ 0 |
| `size` | 20 | 1–100 (`northgate.projection.query.max-page-size`); outside the range → 400 `VALIDATION_ERROR` |

Response envelope: `{ content[], page, size, totalElements, totalPages }`. `totalElements` is exact, so it can
be shown as "N results". Offset pagination: rows may shift between pages while data changes.

### Quote filters: `GET /api/quotes`

| Parameter | Values | Notes |
|---|---|---|
| `status` | `OPEN`, `ISSUED`, `EXPIRED` | Case-insensitive. `EXPIRED` is derived from `expiresAt` at query time. |
| `reviewStatus` | `NOT_REQUIRED`, `PENDING`, `APPROVED`, `REJECTED` | Review queue: `reviewStatus=PENDING` |
| `businessType` | `OFFICE`, `RETAIL_SHOP`, `RESTAURANT`, `WORKSHOP` | |
| `businessIdNumber` | text | Exact match against the normalized number |
| `businessName` | text, max 100 | Case-insensitive **prefix** match (`%` and `_` are literal) |

Sort: newest first (`createdAt` desc, then `quoteId`). Not configurable.

### Policy filters: `GET /api/policies`

| Parameter | Values | Notes |
|---|---|---|
| `status` | `PENDING`, `ACTIVE`, `CANCELLATION_SCHEDULED`, `CANCELLED`, `EXPIRED` | Evaluated for `asOf`. **`ACTIVE` = in force on `asOf`**: it also returns policies whose cancellation is scheduled for a later date (shown as `CANCELLATION_SCHEDULED`). From the effective cancellation date on they are `CANCELLED` and no longer ACTIVE. |
| `policyNumber` | for example `POL-2027-000123`, max 100 | Exact match |
| `businessName` | text, max 100 | Case-insensitive prefix |
| `businessType` | as for quotes | |
| `quoteId` | UUID | The policy issued from a quote |
| `asOf` | `YYYY-MM-DD` | Business date for status evaluation. Default: today (UTC). |

Sort: most recently issued first (`issuedAt` desc, then `policyId`). Movements are sorted chronologically by
aggregate version and creation time.

Invalid enum values, dates or UUIDs return 400 `VALIDATION_ERROR` or `INVALID_REQUEST`.

## 6. Projection synchronization (eventual consistency)

Commands write to the command model. Queries read a **read model** updated asynchronously through RabbitMQ,
usually within milliseconds to seconds. Each view carries:

- `projectedAggregateVersion`: the last aggregate version applied to the view;
- `projectedAt`: when it was applied.

After a command:

1. Keep the `aggregateVersion` from the command response.
2. Navigate to the details page and poll `GET /api/quotes/{id}` or `/api/policies/{id}` with backoff (250 ms,
   500 ms, 1 s, 2 s, …) until `projectedAggregateVersion >= aggregateVersion`. A **404 right after creation
   means "not projected yet"**, not an error.
3. Give up after about 10 s with a non-blocking "Still processing, refresh shortly" message. Do not show an
   error: the command already succeeded.
4. Optionally render from the command response first (optimistic UI), then reconcile.

The issue command returns the **policy's** `aggregateVersion`. Poll the policy, not the quote. The quote view
becomes `ISSUED` on its own version.

Lists can lag in the same way. After a command, refresh lists after the details page has caught up.

## 7. Statuses and movement types

### Quote

| Field | Values | Meaning |
|---|---|---|
| `status` | `OPEN` | Can be issued (if its review allows) until `expiresAt` |
| | `ISSUED` | A policy exists (`policyId`) |
| | `EXPIRED` | Validity ended without issuance (derived at read time, see `evaluatedAt`) |
| `reviewStatus` | `NOT_REQUIRED` | Insured value ≤ the market manual review threshold allows direct issuance |
| | `PENDING` | Needs a RISK_ANALYST or ADMIN decision before issuance |
| | `APPROVED` / `REJECTED` | Decision taken; rejected quotes cannot be issued |

### Policy

`status` is derived from the dates for `asOf` and never stored:

| Value | Meaning |
|---|---|
| `PENDING` | Issued, coverage starts after `asOf` |
| `ACTIVE` | In force, no outstanding cancellation |
| `CANCELLATION_SCHEDULED` | In force; a cancellation takes effect on `scheduledCancellationDate` |
| `CANCELLED` | Cancellation effective on or before `asOf` |
| `EXPIRED` | Coverage ended (`coverageEndDate` < `asOf`) without cancellation |

The cancellation (`PolicyDetails.latestCancellation.status`) is `SCHEDULED`, `WITHDRAWN` or `EFFECTIVE`.
`EFFECTIVE` is derived from the date.

### Premium movements (`PremiumMovement.type`)

| Type | Sign | Produced by |
|---|---|---|
| `ISSUE` | + charge | Issuing the policy |
| `ENDORSEMENT` | ± prorated difference | An endorsement changing the insured value |
| `CANCELLATION` | − refund | Scheduling a cancellation |
| `CANCELLATION_REVERSAL` | + reverses the refund | Withdrawing a scheduled cancellation (`relatedMovementId` points to the reversed movement) |
| `ENDORSEMENT_REVERSAL` | opposite of the endorsement's amount | Withdrawing a pending endorsement (`relatedMovementId` points to the reversed `ENDORSEMENT`; same `policyVersionNumber`) |
| `ADJUSTMENT` | ± | Defined in the ledger model, but **no current API produces it**. Render it generically. |

Movements are immutable. Corrections are new compensating movements. `PolicySummary.netPremium` is the sum of
all movements; it is not the annual premium.

## 8. Money, currency and dates

- **Query views** use the `Money` object: `{"amount": 2244.00, "currency": "EUR"}`.
- **Command responses** use plain decimal fields (`annualPremium`, `financialImpact`, `refund`,
  `reversalAmount`) plus a separate `currency` string.
- **Requests** send `insuredValue` as a JSON number in the market currency selected by `currency` (default EUR).
- **Scale.** Amounts are decimals with the currency's minor-unit scale (2 for EUR). The backend never uses
  floating point.
- **In JavaScript:**
  - display amounts with `CurrencyPipe` or `Intl.NumberFormat` using the returned `currency`;
  - do **not** compute premiums client-side, because the server is authoritative;
  - if arithmetic is unavoidable, use a decimal library.
- **Dates** (`startDate`, `effectiveDate`, `coverageStartDate`, `asOf`, …) are ISO `YYYY-MM-DD` and represent
  business days. Do not convert them to `Date` with a time zone; send them back unchanged. Coverage end dates
  are **inclusive**.
- **Instants** (`createdAt`, `expiresAt`, `projectedAt`, …) are ISO-8601 UTC strings and may carry fractional
  seconds. Display them in the user's time zone.
- **"Today"** for business rules is the server's UTC date.

## 9. Errors

All errors are RFC 9457 `application/problem+json`. The schema is `ProblemDetail` in section 16. Example:

```json
{ "type": "urn:northgate:error:quote-not-found", "title": "Not Found", "status": 404,
  "detail": "…", "instance": "/api/quotes/…", "code": "QUOTE_NOT_FOUND",
  "correlationId": "…", "timestamp": "…" }
```

- **Branch on `code`, never on `detail` or `title`.**
- `errors[]` (`{field, code, message}`) appears on `VALIDATION_ERROR`. Map it to form controls.
- `metadata` is present only for `INVALID_INSURED_VALUE` (`minimum`, `maximum`, `currency`), so a form can
  show the allowed range.
- Show `correlationId` in error dialogs. Every response also carries the `X-Correlation-ID` header, and you may
  send your own.
- **Every 401 is `AUTHENTICATION_FAILED`.** Every 5xx is `INTERNAL_SERVER_ERROR` or `SERVICE_UNAVAILABLE`
  with a generic message.

Codes a client can receive, from `HttpErrorMapper` after sanitization:

| Status | Codes | UI handling |
|---|---|---|
| 400 | `VALIDATION_ERROR`, `INVALID_REQUEST`, `INVALID_INSURED_VALUE`, `INVALID_START_DATE`, `INVALID_EFFECTIVE_DATE`, `INVALID_QUOTE_VALIDITY`, `INVALID_BUSINESS_TYPE`, `INVALID_CURRENCY`, `INSURED_VALUE_UNCHANGED`, `INVALID_PASSWORD`, `PASSWORD_POLICY_VIOLATION`, `PASSWORD_REUSE_NOT_ALLOWED` | Show on the form |
| 401 | `AUTHENTICATION_FAILED` | Refresh once, then go to login |
| 403 | `ACCESS_DENIED`, `USER_INACTIVE`, `CREDENTIALS_LOCKED` | "Not allowed" page or message |
| 404 | `QUOTE_NOT_FOUND`, `POLICY_NOT_FOUND`, `RESOURCE_NOT_FOUND` | For read models right after a command: "not projected yet" (section 6) |
| 409 | `QUOTE_EXPIRED`, `QUOTE_ALREADY_ISSUED`, `QUOTE_REVIEW_REQUIRED`, `QUOTE_REJECTED`, `QUOTE_REVIEW_NOT_PENDING`, `POLICY_ALREADY_EXISTS`, `POLICY_START_DATE_IN_PAST`, `POLICY_NOT_ACTIVE`, `CANCELLATION_ALREADY_SCHEDULED`, `CANCELLATION_NOT_SCHEDULED`, `ENDORSEMENT_ALREADY_SCHEDULED`, `ENDORSEMENT_NOT_PENDING`, `CANCELLATION_ALREADY_EFFECTIVE`, `IDEMPOTENCY_CONFLICT`, `CONCURRENT_MODIFICATION`, `OUTBOX_MESSAGE_NOT_FAILED`, `OUTBOX_MESSAGE_NOT_REPLAYABLE` | Explain the state conflict. For `CONCURRENT_MODIFICATION`, reload and retry with a **new** idempotency key. |
| 500 / 503 | `INTERNAL_SERVER_ERROR`, `SERVICE_UNAVAILABLE` | Generic error with `correlationId` |

Identity codes such as `USER_ALREADY_EXISTS` or `ROLE_ALREADY_ASSIGNED` belong to operations with no HTTP
endpoint yet (section 15).

## 10. Administrative operations (ADMIN)

| Screen | API | Notes |
|---|---|---|
| Pipeline health tile | `GET /api/operations/outbox` | `pending`, `processing`, `published`, `failed`, `oldestUnpublishedOccurredAt`, `publisherEnabled`. Alert when `failed > 0`, or when the oldest unpublished event is minutes old. |
| Failed messages table | `GET /api/operations/outbox/failed?limit=50` | Metadata and `lastError` only; the payload is never exposed. Show the Replay button only when `replayable` is true. |
| Replay | `POST /api/operations/outbox/{eventId}/replay` `{reason}` | Mandatory reason (≤ 500 characters), audited with actor and time. Handle 409 `OUTBOX_MESSAGE_NOT_FAILED` (already done) and 409 `OUTBOX_MESSAGE_NOT_REPLAYABLE` (audit-only event). |
| Stalled aggregates | `GET /api/operations/projections/stalled` | Should normally be empty |
| Checkpoints | `GET /api/operations/projections/checkpoints/{aggregateId}` | Diagnostics for one quote or policy |
| Rebuild read model | `POST /api/operations/projections/rebuild` `{reason}` | **Destructive and synchronous:** clears and replays the read model, so queries are partial until it finishes. It may take long; use a long HTTP timeout and a confirmation dialog. A concurrent rebuild returns 409 `CONCURRENT_MODIFICATION`. |

Dead-letter queue recovery is an operator task on the broker (runbook 2), not an API.

## 11. Frontend capability matrix

These values come from `Role.java` and the permission checks in the controllers and command handlers.
Drive UI visibility from `GET /api/auth/me` → `permissions[]`, not from role names, so future role changes
need no UI change.

| Capability | Permission | ADMIN | AGENT | RISK_ANALYST |
|---|---|:-:|:-:|:-:|
| Log in, refresh, log out, view own profile, change own password | (authenticated) | ✔ | ✔ | ✔ |
| Create quote | QUOTE_CREATE | ✔ | ✔ | ✔ |
| List and view quotes | QUOTE_READ | ✔ | ✔ | ✔ |
| Approve quote (manual review) | QUOTE_APPROVE | ✔ | | ✔ |
| Reject quote | QUOTE_REJECT | ✔ | | ✔ |
| Issue policy from quote | POLICY_ISSUE | ✔ | ✔ | |
| List and view policies, versions, movements | POLICY_READ | ✔ | ✔ | ✔ |
| Endorse policy | POLICY_ENDORSE | ✔ | ✔ | |
| Schedule cancellation | POLICY_CANCEL | ✔ | ✔ | |
| Withdraw cancellation | POLICY_WITHDRAW_CANCELLATION | ✔ | ✔ | |
| Outbox health and failed messages | OUTBOX_READ | ✔ | | |
| Replay failed message | OUTBOX_REPLAY | ✔ | | |
| Projection diagnostics and rebuild | PROJECTION_ADMINISTER | ✔ | | |

ADMIN also holds the permissions `USER_*`, `ROLE_*`, `CREDENTIALS_*`, `SESSION_REVOKE` and `AUDIT_READ`.
**No HTTP endpoint uses them yet**, so do not build screens for them (section 15).

Suggested navigation:

- **AGENT:** Quotes (list, new, details → Issue), Policies (list, details → Endorse, Cancel, Withdraw).
- **RISK_ANALYST:** Review queue (`reviewStatus=PENDING`), Quotes (list, details → Approve, Reject),
  Policies (read-only).
- **ADMIN:** everything above, plus Operations (Pipeline, Failed messages, Projections).

## 12. Dashboard support

Counts come from `totalElements` with `size=1`, one request per tile. All are exact.

### Supported with existing APIs

| Widget | How |
|---|---|
| Quotes by status (OPEN, ISSUED, EXPIRED) | `GET /api/quotes?status=X&size=1` → `totalElements`, one call per status |
| Review queue size and list | `GET /api/quotes?reviewStatus=PENDING` |
| Quotes by review outcome (APPROVED, REJECTED, NOT_REQUIRED) | `reviewStatus` filter counts |
| Quotes or policies by business type (bar or pie chart) | `businessType` filter counts, 4 calls |
| Quote-to-policy conversion ratio | `status=ISSUED` count ÷ total quote count |
| Policies by status on a date (ACTIVE, PENDING, CANCELLATION_SCHEDULED, CANCELLED, EXPIRED) | `GET /api/policies?status=X&asOf=D&size=1`. ACTIVE includes CANCELLATION_SCHEDULED, so subtract for an exclusive "active, no cancellation" figure. |
| Status on a past or future date ("as of" picker) | `asOf` parameter |
| Recent quotes or recently issued policies | First page of the lists (newest first) |
| Policy financial history (one policy) | `/api/policies/{id}/movements`, plus `netPremium` and the version history |
| Search by policy number, business name prefix, quote id | Filters in section 5 |
| Pipeline health and failed-message count (ADMIN) | `/api/operations/outbox`, `/api/operations/outbox/failed` |

### Would require new backend functionality

| Widget or filter | Missing |
|---|---|
| Total or average premium, gross written premium, refunds totals | Aggregation endpoint (sums across policies or movements) |
| Time series (quotes or policies per day or month, trends) | Date-range filters (`createdFrom`/`To`, `issuedFrom`/`To`) or a statistics endpoint |
| "Expiring in the next 30 days", "starting soon" | Coverage-date range filters |
| "My quotes or policies" per agent, agent leaderboard | Creator filter. Views expose `issuedBy` (policies) but there is no `createdBy` filter, nor `createdBy` on quotes. |
| Ledger report across policies (all movements by type or date) | A cross-policy movements query |
| Custom sorting (by premium, name, dates) | Sort parameters (sort order is fixed today) |
| Full-text or contains search, combined multi-value filters (`status=A,B`) | Search capabilities beyond exact and prefix single values |
| Counts in one call (status histogram) | A facet or count endpoint; today one request per bucket |
| Audit trail viewer | An audit query API (`AUDIT_READ` exists, no endpoint) |
| User and role administration, session management, unlock | Identity administration endpoints |
| Rating preview ("what would this cost") without creating a quote | A rating/pricing endpoint; today only `POST /api/quotes` rates |
| DLQ inspection or replay in the UI | A DLQ API (today an operator procedure, runbook 2) |

## 13. Swagger UI, OpenAPI export and TypeScript client generation

### Swagger and OpenAPI URLs

Both are disabled by default. Enable them locally with `OPENAPI_ENABLED=true` and `SWAGGER_UI_ENABLED=true`.

| URL | Content |
|---|---|
| `/swagger-ui/index.html` (and `/swagger-ui.html` redirect) | Swagger UI ("Try it out" must be clicked per operation; authorization is kept in memory only, never persisted) |
| `/v3/api-docs` | OpenAPI 3 JSON |
| `/v3/api-docs.yaml` | OpenAPI 3 YAML |

When disabled, these URLs return 404. Do not enable them in production without access control.

**Signing in from Swagger UI.** The page fetches the CSRF cookie when it loads, and Swagger UI copies it into
`X-XSRF-TOKEN` (`springdoc.swagger-ui.csrf.enabled`). Open **Authentication → POST /api/auth/login**, click
*Try it out*, enter `{"username": "...", "password": "..."}` and execute. The returned `accessToken` is set
as the `bearerAuth` authorization automatically, and so is the token from `/api/auth/refresh`. It lasts 15
minutes and is lost on page reload. After logout the page fetches a new CSRF cookie. See
`SwaggerUiLoginConfiguration`.

### Export

- **From the repository** (Docker required, no running backend needed):

  ```sh
  cd backend
  ./gradlew exportOpenApi        # writes docs/api/openapi.json and docs/api/openapi.yaml
  ```

- **From a running local backend** started with `OPENAPI_ENABLED=true`:

  ```sh
  curl -fsS http://localhost:8080/v3/api-docs      -o openapi.json
  curl -fsS http://localhost:8080/v3/api-docs.yaml -o openapi.yaml
  ```

The committed export is deterministic: keys are ordered, so regenerating without changes gives an identical
file. Diff it in code review to spot contract changes.

### Generating a TypeScript client

These commands were **not executed** as part of the backend verification. Pin the generator version and
review the output.

```sh
# Option A: OpenAPI Generator (Angular services + models)
npx @openapitools/openapi-generator-cli generate \
  -i ../backend/docs/api/openapi.json \
  -g typescript-angular \
  -o src/app/core/api \
  --additional-properties=providedIn=root,stringEnums=true,supportsES6=true

# Option B: ng-openapi-gen (lighter, Angular-specific)
npx ng-openapi-gen --input ../backend/docs/api/openapi.json --output src/app/core/api
```

Notes for generated code:

- Commands declare `Idempotency-Key` as a required header parameter. Pass a key generated per user intent
  (section 4).
- Set the generated base path to `''` (same origin). Do not hard-code `http://localhost:8080`.
- Let the interceptor (section 2) add `Authorization`. Do not configure bearer credentials in the generated
  configuration object, which might persist them.
- Generated money fields are typed `number`. Treat them as display values (section 8).
- Regenerate whenever `docs/api/openapi.json` changes, and commit the result.

## 14. Business rules the UI should anticipate

The server enforces all of these. Mirror them only for better form feedback.

| Rule | Value |
|---|---|
| Quote start date | Today to today + 60 days (UTC) → otherwise 400 `INVALID_START_DATE` |
| Insured value | Within the selected market’s inclusive limits → otherwise 400 `INVALID_INSURED_VALUE` with `metadata.minimum`/`maximum` |
| Quote validity | `validityDays` 1–30, default 30 |
| Manual review | Insured value > `manualReviewThreshold` → `reviewStatus=PENDING`; must be approved before issuance (409 `QUOTE_REVIEW_REQUIRED`; `QUOTE_REJECTED` if rejected) |
| Rating (display only) | Rate per 1,000 of insured value: OFFICE 1.20, RETAIL_SHOP 2.10, RESTAURANT 3.40, WORKSHOP 4.50; ×1.10 above `riskLoadingThreshold`, subject to `minimumPremium`. Never compute it client-side; show the server's `annualPremium`. |
| Issuance | Once per quote (409 `POLICY_ALREADY_EXISTS`); the quote must be OPEN and not expired (409 `QUOTE_EXPIRED`), and its start date must not be in the past (409 `POLICY_START_DATE_IN_PAST`). An agent should issue before the start date passes. |
| Coverage | 12 months from the quote start date, end date inclusive |
| Endorsement and cancellation | The policy must be in force today (409 `POLICY_NOT_ACTIVE`); a new insured value must differ (400 `INSURED_VALUE_UNCHANGED`) |
| Endorsement | One pending (effective after today, not withdrawn) at a time (409 `ENDORSEMENT_ALREADY_SCHEDULED`), so every endorsement is rated against the version in force. The pending one can be withdrawn before it takes effect (409 `ENDORSEMENT_NOT_PENDING` otherwise); the version keeps `withdrawnAt`/`withdrawalReason`, never applies, and an `ENDORSEMENT_REVERSAL` movement cancels its premium change |
| Cancellation | One outstanding at a time (409 `CANCELLATION_ALREADY_SCHEDULED`) |
| Withdrawal | Only before the effective date (409 `CANCELLATION_ALREADY_EFFECTIVE`, or `CANCELLATION_NOT_SCHEDULED`) |
| Reasons | Every command needs a non-blank `reason` (≤ 500 characters), which is stored in the audit log |

## 15. Not available: do not build against these

None of these have an endpoint:

- user management;
- role assignment;
- credential unlock;
- session listing or revocation;
- audit log queries;
- password reset or forgotten password;
- registration;
- rating preview;
- aggregation or statistics;
- date-range filters;
- custom sorting;
- DLQ access;
- file exports.

Administrators are provisioned with the bootstrap procedure (`docs/operations/administrator-bootstrap.md`).
Request missing capabilities from the backend team with the use case; section 12 lists the most likely ones.

## 16. DTO reference

Generated from `docs/api/openapi.json`.

- **Req** = required in requests.
- Response fields that do not apply may be `null`, for example `policyId` on an unissued quote or
  `scheduledCancellationDate` without a cancellation.
- String constraints come from Bean Validation: "not blank, max N" means `@NotBlank @Size(max = N)`.

#### `ApproveQuoteRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `reason` | string | yes | not blank, max 500 chars |

#### `ApproveQuoteResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `quoteId` | string (uuid) |  |  |

#### `CancelPolicyRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `effectiveDate` | string (date) | yes |  |
| `reason` | string | yes | not blank, max 500 chars |

#### `CancelPolicyResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `cancellationId` | string (uuid) |  |  |
| `currency` | string |  |  |
| `effectiveDate` | string (date) |  |  |
| `financialImpact` | number |  |  |
| `policyId` | string (uuid) |  |  |
| `refund` | number |  |  |
| `status` | string |  |  |

#### `ChangePasswordRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `currentPassword` | string | yes | not blank, max 128 chars |
| `newPassword` | string | yes | not blank, max 128 chars |

#### `CreateQuoteRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `currency` | string | no | ISO 4217 code from the market list |
| `businessIdType` | string | yes | NIT, VAT, EIN or OTHER |
| `businessIdNumber` | string | yes | See identification formats below |
| `businessName` | string | yes | not blank, max 255 chars |
| `businessType` | string enum: OFFICE, RETAIL_SHOP, RESTAURANT, WORKSHOP | yes |  |
| `insuredValue` | number | yes |  |
| `reason` | string | yes | not blank, max 500 chars |
| `startDate` | string (date) | yes |  |
| `validityDays` | integer (int32) |  | minimum 1; maximum 30 |

#### `CreateQuoteResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `quoteId` | string (uuid) |  |  |

#### `CurrentUserResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `firstName` | string |  |  |
| `fullName` | string |  |  |
| `lastName` | string |  |  |
| `permissions` | string[] |  |  |
| `roles` | string[] |  |  |
| `userId` | string (uuid) |  |  |
| `username` | string |  |  |

#### `EndorsePolicyRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `effectiveDate` | string (date) | yes |  |
| `insuredValue` | number | yes |  |
| `reason` | string | yes | not blank, max 500 chars |

#### `EndorsePolicyResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `annualPremium` | number |  |  |
| `currency` | string |  |  |
| `effectiveDate` | string (date) |  |  |
| `financialImpact` | number |  |  |
| `policyId` | string (uuid) |  |  |
| `policyVersionNumber` | integer (int64) |  |  |

#### `IssuePolicyRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `reason` | string | yes | not blank, max 500 chars |

#### `IssuePolicyResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `policyId` | string (uuid) |  |  |

#### `LoginRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `password` | string | yes | not blank, max 128 chars |
| `username` | string | yes | not blank, max 100 chars |

#### `LoginResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `accessToken` | string |  |  |
| `expiresAt` | string (date-time) |  |  |
| `expiresIn` | integer (int64) |  |  |
| `sessionExpiresAt` | string (date-time) |  |  |
| `tokenType` | string |  |  |
| `userId` | string (uuid) |  |  |

#### `Money`

Monetary amount with its ISO 4217 currency. Amounts are JSON numbers with the currency's minor-unit scale (2 decimals for EUR) and must be handled as decimals, never as binary floats.

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `amount` | number |  | e.g. `2244.0`; Decimal amount |
| `currency` | string |  | e.g. `EUR`; ISO 4217 currency code |

#### `OperationReasonRequest`

Mandatory operator justification, recorded in the immutable audit log together with the actor and the time.

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `reason` | string | yes | not blank, max 500 chars; e.g. `Queue binding corrected in change CHG-1234; republishing` |

#### `OutboxMessageSummary`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateId` | string (uuid) |  |  |
| `aggregateType` | string |  |  |
| `aggregateVersion` | integer (int64) |  |  |
| `attempts` | integer (int32) |  |  |
| `correlationId` | string (uuid) |  |  |
| `eventId` | string (uuid) |  |  |
| `eventSequence` | integer (int32) |  |  |
| `eventType` | string |  |  |
| `lastError` | string |  |  |
| `occurredAt` | string (date-time) |  |  |
| `replayable` | boolean |  |  |
| `routingKey` | string |  |  |
| `schemaVersion` | integer (int32) |  |  |

#### `OutboxReplayResult`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `auditEventId` | string (uuid) |  |  |
| `eventId` | string (uuid) |  |  |
| `eventType` | string |  |  |
| `previousAttempts` | integer (int32) |  |  |
| `previousError` | string |  |  |
| `replayedAt` | string (date-time) |  |  |
| `routingKey` | string |  |  |

#### `OutboxStatusSummary`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `failed` | integer (int64) |  |  |
| `oldestUnpublishedOccurredAt` | string (date-time) |  |  |
| `pending` | integer (int64) |  |  |
| `processing` | integer (int64) |  |  |
| `published` | integer (int64) |  |  |
| `publisherEnabled` | boolean |  |  |

#### `PageResponsePolicySummary`

Zero-based page of results with a stable sort order and an exact total count

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `content` | PolicySummary[] |  | Items of this page |
| `page` | integer (int32) |  | e.g. `0`; Zero-based page index |
| `size` | integer (int32) |  | e.g. `20`; Requested page size |
| `totalElements` | integer (int64) |  | e.g. `42`; Total matching items |
| `totalPages` | integer (int64) |  | e.g. `3`; Total pages |

#### `PageResponsePremiumMovement`

Zero-based page of results with a stable sort order and an exact total count

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `content` | PremiumMovement[] |  | Items of this page |
| `page` | integer (int32) |  | e.g. `0`; Zero-based page index |
| `size` | integer (int32) |  | e.g. `20`; Requested page size |
| `totalElements` | integer (int64) |  | e.g. `42`; Total matching items |
| `totalPages` | integer (int64) |  | e.g. `3`; Total pages |

#### `PageResponseQuoteView`

Zero-based page of results with a stable sort order and an exact total count

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `content` | QuoteView[] |  | Items of this page |
| `page` | integer (int32) |  | e.g. `0`; Zero-based page index |
| `size` | integer (int32) |  | e.g. `20`; Requested page size |
| `totalElements` | integer (int64) |  | e.g. `42`; Total matching items |
| `totalPages` | integer (int64) |  | e.g. `3`; Total pages |

#### `PolicyCancellation`

Latest cancellation request

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `cancellationId` | string (uuid) |  |  |
| `effectiveDate` | string (date) |  | e.g. `2027-09-01` |
| `reason` | string |  |  |
| `requestedAt` | string (date-time) |  |  |
| `requestedBy` | string (uuid) |  |  |
| `status` | string enum: SCHEDULED, EFFECTIVE, WITHDRAWN |  | SCHEDULED or WITHDRAWN as stored; EFFECTIVE derived from the effective date |
| `withdrawalReason` | string |  |  |
| `withdrawnAt` | string (date-time) |  |  |
| `withdrawnBy` | string (uuid) |  |  |

#### `PolicyDetails`

Policy with its complete version history and latest cancellation. Premium movements are served by GET /api/policies/{id}/movements (paginated).

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `issueReason` | string |  |  |
| `issuedBy` | string (uuid) |  |  |
| `latestCancellation` | PolicyCancellation |  |  |
| `marketId` | string |  | e.g. `EXERCISE_EUR` |
| `marketVersion` | integer (int32) |  | e.g. `1` |
| `summary` | PolicySummary |  |  |
| `versions` | PolicyVersion[] |  | All versions ordered by version number |

#### `PolicySummary`

Projected policy evaluated for the business date asOf. current* fields describe the version in force on asOf and are null when the policy has no coverage that day.

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `asOf` | string (date) |  | e.g. `2027-03-15`; Business date used for the evaluation |
| `businessName` | string |  | e.g. `Trattoria Roma` |
| `businessType` | string |  | e.g. `RESTAURANT` |
| `coverageEndDate` | string (date) |  | e.g. `2028-01-31`; Coverage end (inclusive): start + 12 months - 1 day |
| `coverageStartDate` | string (date) |  | e.g. `2027-02-01`; Coverage start (inclusive) |
| `currency` | string |  | e.g. `EUR` |
| `currentAnnualPremium` | Money |  | Annual premium of the version in force |
| `currentInsuredValue` | Money |  |  |
| `currentVersionNumber` | integer (int64) |  | e.g. `1`; Version in force on asOf |
| `issuedAt` | string (date-time) |  |  |
| `latestVersionNumber` | integer (int64) |  | e.g. `2`; Most recently created policy version (may not be in force yet) |
| `netPremium` | Money |  | Sum of all premium movements (charges minus refunds); not the annual premium |
| `policyId` | string (uuid) |  |  |
| `policyNumber` | string |  | e.g. `POL-2027-000123` |
| `projectedAggregateVersion` | integer (int64) |  | e.g. `3`; Last policy aggregate version applied to this view |
| `projectedAt` | string (date-time) |  |  |
| `quoteId` | string (uuid) |  |  |
| `scheduledCancellationDate` | string (date) |  | Effective date of the outstanding cancellation |
| `status` | string enum: PENDING, ACTIVE, CANCELLATION_SCHEDULED, CANCELLED, EXPIRED |  | Derived from the dates for asOf, never stored |

#### `PolicyVersion`

Immutable contractual version of a policy

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  | e.g. `2`; Policy aggregate version that created this version |
| `annualPremium` | Money |  |  |
| `createdAt` | string (date-time) |  |  |
| `createdBy` | string (uuid) |  |  |
| `effectiveDate` | string (date) |  | e.g. `2027-06-01`; First day the version is in force |
| `insuredValue` | Money |  |  |
| `previousVersionNumber` | integer (int64) |  | e.g. `1` |
| `reason` | string |  |  |
| `versionNumber` | integer (int64) |  | e.g. `2` |

#### `PremiumMovement`

Immutable ledger movement. Charges are positive, refunds negative. Corrections are new compensating movements, never edits.

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `amount` | Money |  | Signed amount (actual-day proration, inclusive dates) |
| `cancellationId` | string (uuid) |  |  |
| `createdAt` | string (date-time) |  |  |
| `effectiveDate` | string (date) |  |  |
| `movementId` | string (uuid) |  |  |
| `performedBy` | string (uuid) |  |  |
| `policyVersionNumber` | integer (int64) |  | Policy version the movement belongs to, if any |
| `reason` | string |  |  |
| `relatedMovementId` | string (uuid) |  | Movement compensated or reversed by this one |
| `type` | string enum: ISSUE, ENDORSEMENT, CANCELLATION, ENDORSEMENT_REVERSAL, CANCELLATION_REVERSAL, ADJUSTMENT |  |  |

#### `ProblemDetail`

RFC 9457 Problem Details

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `code` | string | yes | e.g. `QUOTE_NOT_FOUND`; Stable machine-readable error code; branch on this, never on detail |
| `correlationId` | string | yes | e.g. `8d0f4c3a-2b1e-4c5d-9e8f-7a6b5c4d3e2f` |
| `detail` | string |  | e.g. `Quote ... is not available in the read model` |
| `errors` | object[] |  | Field validation errors (VALIDATION_ERROR) |
| `instance` | string (uri) |  | e.g. `/api/quotes/3f1d8f9c-...` |
| `metadata` | object |  | Allow-listed, non-sensitive details |
| `status` | integer (int32) | yes | e.g. `404` |
| `timestamp` | string (date-time) | yes |  |
| `title` | string | yes | e.g. `Not Found` |
| `type` | string (uri) | yes | e.g. `urn:northgate:error:quote-not-found` |

#### `ProjectionCheckpointSummary`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateId` | string (uuid) |  |  |
| `consumer` | string |  |  |
| `lastAppliedAt` | string (date-time) |  |  |
| `lastAppliedEventId` | string (uuid) |  |  |
| `lastAppliedVersion` | integer (int64) |  |  |

#### `QuoteView`

Projected quote (CQRS read model). Eventually consistent with the command side: compare projectedAggregateVersion with the aggregateVersion returned by a command.

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `annualPremium` | Money |  | Original quoted annual premium (preserved at issuance) |
| `businessIdType` | string or null | | Null on legacy quotes |
| `businessIdNumber` | string or null | | Normalized number, null on legacy quotes |
| `businessName` | string |  | e.g. `Trattoria Roma` |
| `businessType` | string enum: OFFICE, RETAIL_SHOP, RESTAURANT, WORKSHOP |  | e.g. `RESTAURANT` |
| `createdAt` | string (date-time) |  |  |
| `evaluatedAt` | string (date-time) |  | Instant at which date-derived status was evaluated |
| `expiresAt` | string (date-time) |  | Quote validity end (exclusive instant) |
| `insuredValue` | Money |  |  |
| `issuedAt` | string (date-time) |  |  |
| `manualReviewRequired` | boolean |  | Whether the quote was routed to manual review |
| `marketId` | string |  | e.g. `EXERCISE_EUR`; Market configuration identifier |
| `marketVersion` | integer (int32) |  | e.g. `1`; Immutable market configuration version used for rating |
| `policyId` | string (uuid) |  | Issued policy, if any |
| `projectedAggregateVersion` | integer (int64) |  | e.g. `2`; Last aggregate version applied to this view |
| `projectedAt` | string (date-time) |  |  |
| `quoteId` | string (uuid) |  | e.g. `3f1d8f9c-6a51-4f7e-9a0b-2c5e1d7a9b10` |
| `reviewStatus` | string enum: NOT_REQUIRED, PENDING, APPROVED, REJECTED |  |  |
| `reviewedAt` | string (date-time) |  |  |
| `startDate` | string (date) |  | e.g. `2027-02-01`; Requested coverage start date |
| `status` | string enum: OPEN, ISSUED, EXPIRED |  | OPEN or ISSUED as stored; EXPIRED derived from expiresAt at query time |

#### `RebuildReport`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `eventsRead` | integer (int64) |  |  |
| `eventsReplayed` | integer (int64) |  |  |
| `eventsSkipped` | integer (int64) |  |  |
| `finishedAt` | string (date-time) |  |  |
| `rebuildId` | string (uuid) |  |  |
| `stalledAggregates` | integer (int32) |  |  |
| `startedAt` | string (date-time) |  |  |

#### `RefreshTokenResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `accessToken` | string |  |  |
| `expiresAt` | string (date-time) |  |  |
| `expiresIn` | integer (int64) |  |  |
| `sessionExpiresAt` | string (date-time) |  |  |
| `tokenType` | string |  |  |

#### `RejectQuoteRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `reason` | string | yes | not blank, max 500 chars |

#### `RejectQuoteResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `quoteId` | string (uuid) |  |  |

#### `StalledAggregateSummary`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateId` | string (uuid) |  |  |
| `consumer` | string |  |  |
| `highestStagedVersion` | integer (int64) |  |  |
| `lastAppliedVersion` | integer (int64) |  |  |
| `lowestStagedVersion` | integer (int64) |  |  |
| `oldestStagedAt` | string (date-time) |  |  |
| `stagedEventCount` | integer (int32) |  |  |

#### `WithdrawCancellationRequest`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `reason` | string | yes | not blank, max 500 chars |

#### `WithdrawCancellationResponse`

| Field | Type | Req | Constraints / example |
|---|---|---|---|
| `aggregateVersion` | integer (int64) |  |  |
| `cancellationEffectiveDate` | string (date) |  |  |
| `cancellationId` | string (uuid) |  |  |
| `currency` | string |  |  |
| `financialImpact` | number |  |  |
| `policyId` | string (uuid) |  |  |
| `reversalAmount` | number |  |  |
| `status` | string |  |  |

### Markets and company identification

GET `/api/quotes/markets` returns `defaultCurrency` and an array named `markets`.
Each entry contains the simulation metadata plus rates keyed by business type.
Use the returned limits, term and date window. Both create and simulation accept
an optional `currency`. An unsupported code returns 400 `UNSUPPORTED_CURRENCY`.
The server interprets amounts in that currency without converting them.
EUR, USD and COP all use two decimal places. Quotes retain their original market ID and version.

| Currency | Insured range | Minimum premium | Loading and review above |
|---|---|---|---|
| EUR | 10,000–2,000,000 | 150 | 500,000 |
| USD | 11,000–2,150,000 | 160 | 535,000 |
| COP | 38,000,000–7,500,000,000 | 560,000 | 1,880,000,000 |

Create requires identification. The number is trimmed and stored as typed; only its
length is checked: 1–20 characters, whatever the type (NIT, VAT, EIN or OTHER). An empty
or longer number returns 400 `INVALID_BUSINESS_ID`. A change to identification or currency
requires a fresh idempotency key.

### Quote simulation

POST `/api/quotes/simulations` with bearer permission QUOTE_CREATE and no idempotency key.
Send e.g. `{"currency":"USD","businessType":"RESTAURANT","insuredValues":[400000,500000,600000]}`.
Supply 1–20 positive amounts. An amount outside market limits rejects the entire batch
with 400 INVALID_INSURED_VALUE. The 200 response contains market limits, thresholds,
term and start window plus ordered options with premium components and review flags.
Use these amounts directly. Simulation creates no quotation or events.
