# Acceptance criteria

IDs follow the [scope](alcance.md). Unless stated otherwise, the market is EUR
v1. Each row reads as "Given / When / Then". The links point to the tests that
cover each row (main backend and BFF; the simple backend runs the same flows in
`ApiFlowTest` against the same OpenAPI contract).

| ID | Given | When | Then | Evidence |
|---|---|---|---|---|
| R01.1 | A restaurant insured for 100,000 EUR | It is quoted | The annual premium is 340.00 EUR | [Lifecycle][c] |
| R01.2 | An office insured for 10,000 EUR | The premium is calculated | The 150.00 EUR minimum applies | [Rating][t] |
| R01.3 | An office insured for 125,012.50 EUR | 150.015 is rounded with HALF_UP | The result is 150.02 EUR | [Rating][t] |
| R02.1 | Several projected quotes | Pages are walked after rebuilding the views | Order and exact total are kept | [Queries][q] |
| R02.2 | An existing policy | Its detail and movements are requested by id | The BFF returns the matching versions and movements | [Policies BFF][p] |
| R03.1 | A valid, enabled quote | It is issued, then issued again with a new key | The first creates the policy and the second returns 409 POLICY_ALREADY_EXISTS | [Lifecycle][c] |
| R03.2 | An open quote | The clock reaches expiredAt | The query returns EXPIRED | [Projection][v] |
| R03.3 | An expired quote | Issuing is attempted | It is rejected with QUOTE_EXPIRED | [Quote][qa] |
| R03.4 | Start on 2023-03-01 | The annual term is calculated | It ends on 2024-02-29 inclusive and has 366 days | [Proration][pr] |
| R04.1 | An active restaurant policy for 100,000 EUR | It is endorsed to 150,000 EUR | 201 is returned, the impact is positive and two versions are shown | [Lifecycle][c], [Policies BFF][p] |
| R04.2 | Premium rising from 340 to 510 EUR with 183 of 366 days left | The endorsement is applied | The adjustment is +85.00 EUR | [Proration][pr] |
| R04.3 | A policy with a scheduled (not yet effective) endorsement | Another endorsement or its simulation is attempted, with any date | 409 ENDORSEMENT_ALREADY_SCHEDULED is returned | [Policy][d], [Simulation][ps] |
| R04.4 | A policy with a scheduled endorsement | It is withdrawn before its effective date | The version is marked withdrawn and never takes effect, an ENDORSEMENT_REVERSAL movement offsets the adjustment, and a new endorsement is allowed | [Lifecycle][c], [Policy][d] |
| R04.S | An active policy | POST /api/policies/{id}/endorsements/simulation | The impact is shown without changing the policy or the ledger | [Simulation][ps] |
| R05.1 | Annual premium of 340 EUR and term from 2023-03-01 to 2024-02-29 | It is cancelled effective 2023-09-01 | 182 days remain and the impact is −169.07 EUR | [Proration][pr] |
| R05.2 | An active policy | A cancellation is scheduled and withdrawn before it takes effect | The first impact is negative and the policy is ACTIVE again | [Lifecycle][c], [Policies BFF][p] |
| R05.3 | A scheduled cancellation | Withdrawal is attempted on the effective date | The domain rejects the withdrawal | [Policy][d] |
| R05.S | An active policy | POST /api/policies/{id}/cancel/simulation | The refund is shown without changing the policy or the ledger | [Simulation][ps] |
| R06.1 | Issue for 340 EUR followed by an endorsement, a cancellation and its withdrawal | The history is requested | There are four movements and the net premium equals 340 EUR plus the endorsement adjustment | [Lifecycle][c] |
| R07.1 | A 500,000 EUR threshold | 500,000 and 500,001 EUR are quoted | The first is NOT_REQUIRED and the second PENDING | [Quote][qa] |
| R07.2 | A new version raises the threshold to 550,000 EUR | 500,001 EUR is quoted before and after the change | The earlier quote stays PENDING and the new one is NOT_REQUIRED | [Quote][qa] |
| R07.3 | An office for 600,000 EUR | Issuing is attempted before and after approval | First 409 QUOTE_REVIEW_REQUIRED, then 201 with a 792.00 EUR premium | [Lifecycle][c] |
| R07.4 | A rejected quote | Issuing is attempted | No policy is created | [Quote][qa] |
| NFR1.1 | An event with a correlation id | The consumer records the processing | The record keeps the same correlationId | [Events][e] |
| NFR1.2 | Two concurrent requests with the same key and content | The quote is created | Only one quote is stored and the response is replayed | [Concurrency][i], [Quotes BFF][b] |
| NFR2.1 | A negative page or an unknown quote id | The API is called | It returns 400 VALIDATION_ERROR or 404 QUOTE_NOT_FOUND with a correlationId | [Queries][q] |
| NFR2.2 | Invalid fields in the body | The BFF validates the quote | Problem Details lists the fields in errors[] | [Quotes BFF][b] |

[c]: ../src/backend/src/test/java/com/northgate/insurance/e2e/PolicyLifecycleEndToEndTest.java
[t]: ../src/backend/src/test/java/com/northgate/insurance/rating/internal/domain/service/RatingServiceTest.java
[q]: ../src/backend/src/test/java/com/northgate/insurance/api/QueryAndOperationsApiTest.java
[v]: ../src/backend/src/test/java/com/northgate/insurance/projection/application/QuoteProjectionProcessorTest.java
[d]: ../src/backend/src/test/java/com/northgate/insurance/policy/internal/domain/aggregates/PolicyTest.java
[e]: ../src/backend/src/test/java/com/northgate/insurance/projection/persistence/ProcessedEventRepositoryAdapterTest.java
[i]: ../src/backend/src/test/java/com/northgate/insurance/api/IdempotentCommandConcurrencyTest.java
[p]: ../src/frontend/src/api/bff/policies/tests/policies.test.ts
[b]: ../src/frontend/src/api/bff/quotes/tests/quotes.test.ts
[qa]: ../src/backend/src/test/java/com/northgate/insurance/quotation/internal/domain/aggregates/QuoteAcceptanceTest.java
[pr]: ../src/backend/src/test/java/com/northgate/insurance/policy/internal/domain/services/ProrationTest.java
[ps]: ../src/backend/src/test/java/com/northgate/insurance/e2e/PolicySimulationTest.java
