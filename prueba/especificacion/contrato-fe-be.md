# FE ↔ BE contract

The browser uses the [Express BFF](../src/frontend/src/api/bff/) with a session
cookie and CSRF protection. Express keeps the tokens and sends a Bearer token
to Spring when needed. See the BFF Swagger at
[`/api/docs`](http://localhost:4200/api/docs) during development and the Spring
OpenAPI in [YAML](../src/backend/docs/api/openapi.yaml) or
[JSON](../src/backend/docs/api/openapi.json) for required fields, types and
statuses.

Both backends (main and simple) serve this same contract. The BFF picks one
with `BFF_BACKEND=current|simple`. Angular sends `X-API-Version: v1` and the BFF
calls `/api/v1/...` on the backend (the main backend also accepts `/api/...`).

## Routes

Both columns omit the `/api` prefix. "Same" keeps the method and path, with the
parameters replaced by their values. Alternatives in braces are separate
routes. A page includes `content, page, size, totalElements, totalPages`.

| BFF | Spring | Input → output visible to the browser |
|---|---|---|
| GET auth/csrf | Local; Express calls GET auth/csrf separately | No body → CSRF cookie, 204 |
| POST auth/login | Same, then GET auth/me | username, password → session and profile |
| GET auth/session | BFF session | Cookie → user, roles and permissions |
| POST auth/logout | Same | Session → signed out, 204 |
| POST auth/change-password | Same | currentPassword, newPassword → 204 |
| POST auth/forgot-password | POST auth/temporary-password | login → generic 202. Express handles the temporary password and the email |
| GET content/pages/:page | Local | Page → texts |
| GET users/roles | GET roles | No body → roles and permissions |
| POST users | Same | username, email, firstName, lastName, idType, idNumber, roles → created user |
| GET markets | Same | No body → market versions and validity periods (MARKET_MANAGE) |
| POST markets/versions | Same | Market rules → new version |
| POST markets/periods | Same | Version and dates → scheduled period |
| POST markets/periods/:id/end | Same | End date → period ended |
| DELETE markets/periods/:id | Same | No body → future period cancelled |
| GET quotes/markets | Same | No body → active markets and limits |
| POST quotes/simulations | Same | businessType, insuredValues, currency → simulated premiums |
| GET quotes | Same | Filters and paging → page of quotes |
| GET quotes/:id | Same | Id → business, amount, premium, validity and review |
| POST quotes | Same | businessName, businessType, businessIdType, businessIdNumber, insuredValue, currency, startDate, validityDays, reason → quoteId, aggregateVersion |
| POST quotes/:id/{approve,reject} | Same | reason → quoteId, aggregateVersion |
| POST quotes/:id/issue | Same | reason → policyId, aggregateVersion |
| GET policies | Same | Filters and paging → page of policies |
| GET policies/:id | Same | Id → summary, versions and latest cancellation |
| GET policies/:id/movements | Same | Id and paging → page of movements |
| POST policies/:id/endorsements/simulation | Same | insuredValue, effectiveDate → impact preview (see below) |
| POST policies/:id/endorsements | Same | effectiveDate, insuredValue, reason → version, premium and impact |
| POST policies/:id/endorsements/:version/withdraw | Same | reason → pending endorsement withdrawn, reversal and impact |
| POST policies/:id/cancel/simulation | Same | effectiveDate → refund preview (see below) |
| POST policies/:id/cancel | Same | effectiveDate, reason → cancellation, status, refund and impact |
| POST policies/:id/cancellation/withdraw | Same | reason → status, reversal and impact |
| GET operations/outbox | Same | No body → publisher status and counters |
| GET operations/outbox/failed | Same | Query → failed messages |
| POST operations/outbox/:eventId/replay | Same | reason → replay result |
| GET operations/projections/stalled | Same | Query → stalled aggregates |
| GET operations/projections/checkpoints/:aggregateId | Same | Id → checkpoints |
| POST operations/projections/rebuild | Same | reason → rebuild result |

The operations routes exist only in the main backend (the simple one has no
outbox relay to watch or read model to rebuild).

The BFF calls `POST /api/auth/refresh` internally. It forwards
`Idempotency-Key` when creating users and when creating, deciding or issuing
quotes, endorsing, withdrawing an endorsement, cancelling or withdrawing a
cancellation. Simulations need no key. Commands return the committed version;
in the main backend the query may show it a moment later.

## Errors

Problem Details include `type` with the pattern `urn:northgate:error:<code>`,
`title`, `status`, `detail`, `instance`, `code`, `correlationId` and
`timestamp`. For example, `QUOTE_NOT_FOUND` maps to
`urn:northgate:error:quote-not-found`. When there are field errors, `errors` is
a list of `{field, code, message}` objects. It may be omitted when empty. The
BFF's own validation errors use the same shape.

### Policy simulations

Both POSTs require a session and CSRF, without `Idempotency-Key`. They return
200 with policyId, effectiveDate, termStart, termEnd, termDays, remainingDays
and currency. Dates are ISO and amounts are numbers in the policy's currency.
They apply the command's validations and errors without recording anything.

| Route | Permission | Body | Extra fields |
|---|---|---|---|
| /api/policies/:id/endorsements/simulation | POLICY_ENDORSE | insuredValue, effectiveDate | currentInsuredValue, newInsuredValue, currentAnnualPremium, newAnnualPremium, annualPremiumDifference, ratePerMille, minimumPremium, riskLoadingFactor, riskLoadingThreshold, currentBreakdown, newBreakdown, financialImpact (signed, with adjustments) |
| /api/policies/:id/cancel/simulation | POLICY_CANCEL | effectiveDate | annualPremium, refund (positive) |
