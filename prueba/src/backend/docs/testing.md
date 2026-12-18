# Testing

## Running

```bash
# Colima (macOS) — Testcontainers needs the Docker socket:
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock

./gradlew test            # everything (Docker required)
./gradlew check           # tests + verification tasks
./gradlew exportOpenApi   # regenerate docs/api/openapi.{json,yaml} from the verified document
```

- **A skipped test fails the build.** Database and broker tests can never silently disappear when Docker is
  missing. `-PallowSkippedTests` exists only for deliberate partial runs.
- **Isolation.** Every database and broker test uses Testcontainers:
  - PostgreSQL `postgres:17-alpine` and RabbitMQ `rabbitmq:4.2-management`, one container each per JVM;
  - a random JWT signing secret (`northgate.identity.jwt.secret`).
  Context tests override every connection property, so they never touch the developer's database, broker or
  `secrets/` keys, whatever environment variables are set.

## Test contexts

| Base class | Database | Messaging | Docs | Used by |
|---|---|---|---|---|
| `ApplicationIntegrationTest` | `northgate_it` | publisher and consumers **off** (production defaults) | off | context, REST, auth, idempotency, query and operations APIs, outbox publication with a test-built publisher |
| `MessagingIntegrationTest` | `northgate_messaging` | publisher and consumers **on**, short intervals | on | end-to-end lifecycle, delivery semantics, Swagger |

Plain JDBC tests use `ReadModelPostgres` (projection) or a dedicated database (`migration_v23`).

## End-to-end scenarios

| Scenario | Test |
|---|---|
| A: business lifecycle through RabbitMQ (quote, review, issue, endorse, cancel, withdraw; queries; ledger) | `e2e.PolicyLifecycleEndToEndTest` |
| B: concurrent idempotent retries | `api.IdempotentCommandConcurrencyTest` |
| C: RabbitMQ outage and recovery with confirms | `platform.messaging.OutboxPublicationIntegrationTest#brokerOutage…` |
| D: duplicate and out-of-order delivery | `e2e.ProjectionDeliveryEndToEndTest#outOfOrderAndDuplicate…` |
| E: login, refresh rotation, reuse detection, logout, CSRF | `api.AuthenticationFlowTest` |
| F: Swagger and OpenAPI | `documentation.OpenApiDocumentationTest`, `api.QueryAndOperationsApiTest#apiDocumentationIsDisabledByDefault` |
| G: schema evolution (legacy schema 1, unsupported schema to DLQ, V23 on existing data) | `e2e.ProjectionDeliveryEndToEndTest`, `platform.persistence.IntegrationEventSchemaV2MigrationTest` |
| H: exhausted message, audited replay | `platform.messaging.OutboxPublicationIntegrationTest#exhaustedMessage…` |
| H2: retired audit-only events are never replayable | `platform.messaging.OutboxPublicationIntegrationTest#retiredAuditOnlyEvents…`, `OutboxReplayPolicyTest` |
| DLQ recovery procedure (runbook 2, executed literally) | `e2e.ProjectionDeliveryEndToEndTest#deadLetteredMessagesAreRecovered…` |
| ACTIVE filter across the effective cancellation date | `projection.application.PolicyProjectionProcessorTest#activeFilterKeepsAScheduledCancellation…` |
