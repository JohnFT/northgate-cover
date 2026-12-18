# Main backend

Spring Boot 4.2 on Java 21 (Gradle). It serves the Northgate Cover API on port
8080 under `/api/v1/...` (and `/api/...` as an alias).

**Where this fits.** This backend shows an architecture built to scale: a
modular monolith whose modules could later become separate services, with
CQRS, a transactional outbox and RabbitMQ events. The simple backend
(`../simple-backend`) serves the same contract with a plain layered design.
[docs/ARCHITECTURE.md](../../../docs/ARCHITECTURE.md) explains both and when to
choose each.

## Modules

`com.northgate.insurance`, one package per module (Spring Modulith). A module
exposes only its `api` package; the rest is `internal`, organized as
`domain` → `application` (command handlers, ports) → `adapter/in/web`,
`adapter/out/persistence`.

| Module | Responsibility |
|---|---|
| `identity` | Sign-in, sessions, refresh-token rotation, passwords, permissions |
| `user` | Users, roles, temporary passwords |
| `rating` | Markets, versions and validity periods; premium calculation |
| `quotation` | Quotes and risk review (approve / reject) |
| `policy` | Issue, endorse, cancel, withdraw, simulations, proration |
| `ledger` | Append-only premium movements |
| `projection` | Read model (`read_model` schema) filled from events; query API |
| `operations` | Outbox and projection monitoring, replay and rebuild endpoints |
| `sync` | Import events from the simple backend |
| `platform` | Outbox relay, RabbitMQ, idempotency, errors, API versioning, clock |
| `shared` | Value objects and errors used by every module |

`ModularArchitectureTest`, `HexagonalArchitectureTest` and
`ProjectionArchitectureTest` fail the build when a boundary is crossed.

## Run

```sh
# from the repository root: infrastructure and .env (see the root README)
docker compose up -d
cd prueba/src/backend && ./gradlew bootRun
```

Set `OUTBOX_PUBLISHER_ENABLED=true` and `PROJECTION_CONSUMERS_ENABLED=true` in
`.env` so queries see new data. Swagger UI (http://localhost:8080/swagger-ui.html)
needs `OPENAPI_ENABLED=true` and `SWAGGER_UI_ENABLED=true`; it is on in the
preview. How to sign in from it: [docs/RUNNING.md](../../../docs/RUNNING.md#4-using-swagger).

## Test

```sh
./gradlew test    # needs Docker (Testcontainers); see testing.md for Colima
```

## Documentation

| Document | Content |
|---|---|
| [docs/adr/](docs/adr/) | Decisions: sessions (0001), idempotency (0002), CQRS projections (0003), events and async pipeline (0004), Angular SSR BFF (0005) |
| [docs/api/](docs/api/) | OpenAPI contract (YAML and JSON), also used by the simple backend's tests |
| [docs/messaging/event-contracts.md](docs/messaging/event-contracts.md) | Event envelope and payloads |
| [docs/operations/](docs/operations/) | Administrator bootstrap and messaging runbooks |
| [docs/testing.md](docs/testing.md) | How to run the tests |
| [docs/frontend-handoff.md](docs/frontend-handoff.md) | Integration guide written for the frontend |
| [docs/final-report.md](docs/final-report.md), [docs/implementation-status.md](docs/implementation-status.md) | Snapshot of the backend phase (2026-12-17) |
| [docs/ai-usage.md](docs/ai-usage.md) | AI usage during the backend phase |
