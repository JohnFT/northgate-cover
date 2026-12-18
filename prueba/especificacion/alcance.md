# Scope

The exercise assumes a single agent, amounts in EUR and about four hours of
work. The [technical report](../src/backend/docs/final-report.md) contains a
provisional mapping. Since the full brief is not in the repository, its order
is kept for R01 and R03–R06, queries are grouped in R02 and risk review is
assigned to R07, as the brief states.

| Requirement | Outcome |
|---|---|
| R01 | Quote by business activity and insured value, with minimum premium, risk loading and validity period. |
| R02 | Search and view quotes and policies with filters and paging. |
| R03 | Issue one annual policy per valid, enabled quote. |
| R04 | Change the insured value with an endorsement that creates a new version and a prorated adjustment. Only one pending endorsement at a time; a pending endorsement can be withdrawn before it takes effect. |
| R05 | Cancel with a prorated refund, and withdraw a future cancellation with a reversal. |
| R06 | View premium movements and the net balance without ever deleting history. |
| R07 | Require review when the insured value exceeds the market threshold, and allow approving or rejecting. |

NFR1 requires traceability of operations and NFR2 consistent errors. Out of the
base scope: identity management, separation of duties, other currencies and
distributed infrastructure. Recording premiums does not imply collecting money
or bank transfers.

Every amount shown in the UI (quote premiums, endorsement and cancellation
previews) is calculated by the backend; the browser does no business math.

## Extensions implemented

| Extension | Reason |
|---|---|
| USD and COP markets, EUR by default | Apply each market's own rates and limits. |
| Market administration (versions and validity periods) | Change rates and thresholds without a deployment; existing quotes keep the version they were priced with. |
| Authentication and roles (`ADMIN`, `AGENT`, `RISK_ANALYST`) | Separate issuing, risk review and administration. |
| CQRS read model | Optimize searches and rebuild views from events. |
| Transactional outbox and RabbitMQ | Retry delivery after the business change is committed. |
| Redis | Share BFF sessions between instances. |
| Express BFF with SSR | Single entry point to the backend; preloads authorized views without exposing tokens. |
| Endorsement and cancellation simulation endpoints | Show the exact impact before confirming, calculated by the backend. |
| Second, simple backend with two-way sync | Show the same business as a plain layered monolith with the same contract (see [Why two backends](../../README.md#why-two-backends)). |
