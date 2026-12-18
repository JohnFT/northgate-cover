# Tests

The automated tests live next to the code of each module, where Gradle and
Angular look for them by convention. Moving them here would mean reconfiguring
both builds for no gain. This folder indexes them and holds the manual tests.

| Suite | Location | What it covers | How to run (from the root) |
| --- | --- | --- | --- |
| Main backend (JUnit, Testcontainers) | [`src/backend/src/test/java`](../src/backend/src/test/java/com/northgate/insurance/) | Domain (rating, proration, quote, policy), HTTP API, idempotency, projections, messaging, sync, module boundaries and full flows (`e2e/`) | `(cd prueba/src/backend && ./gradlew test)` |
| Simple backend (JUnit, Testcontainers) | [`src/simple-backend/src/test/java`](../src/simple-backend/src/test/java/) | Business rules, full HTTP flow checked against the main backend's OpenAPI (`ApiFlowTest`), sync, folder rules (`ArchitectureTest`) | `(cd prueba/src/simple-backend && ./gradlew test)` |
| BFF (Vitest) | `src/frontend/src/api/**/tests` | Validation, error format, session, CSRF, API version and the quote, policy, market and operations proxies | `(cd prueba/src/frontend && npm run test:bff)` |
| Angular (Vitest) | `src/frontend/src/app/**/*.spec.ts` | SPA components, stores and services | `(cd prueba/src/frontend && npm test)` |
| Preview smoke test | [`preview/check.mjs`](../../preview/check.mjs) | Sign-in, queries, SSR and sign-out against the running preview | `node preview/check.mjs` |
| Preview sync test | [`preview/sync-check.mjs`](../../preview/sync-check.mjs) | A policy created in each backend reaches the other and can be endorsed there | `node preview/sync-check.mjs` |
| Browser (Playwright) | [`tests/e2e`](e2e/README.md) | Main flows in Chromium against both backends and at phone size: sign-in, quote (R01), risk review (R02), issue (R03), endorse and withdraw (R04), cancel and withdraw (R05), ledger (R06); screenshots of key panels and an axe-core accessibility scan | `prueba/tests/e2e/run-in-docker.sh` |
| Manual | [casos-manuales.md](casos-manuales.md) | Browser walkthroughs with the expected result | With `./preview.sh` |

The backend and BFF tests that use Testcontainers need Docker; the Colima setup
is in the [main README](../../README.md#testing). The mapping between
acceptance criteria and tests is in
[criterios-aceptacion.md](../especificacion/criterios-aceptacion.md).
