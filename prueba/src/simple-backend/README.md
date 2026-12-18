# Simple backend

The same business as `../backend` (quotes, risk review, issue, endorse, cancel,
withdraw, movements, users) in a plain n-layer Spring Boot API: about 3.2k lines
instead of 38.7k. It is an independent API on port 8090 with its own schema
`simple` in the same PostgreSQL database.

## Layers

| Package      | Role |
|--------------|------|
| `controller` | HTTP only: validate the body, read the actor from the token, call one task. |
| `task`       | One use case per class (`CreateQuoteTask`, `EndorsePolicyTask`…). Owns the transaction. |
| `rules`      | Pure business rules, no Spring or SQL: rating, proration, policy status, markets. |
| `repository` | One class per table, plain SQL with `NamedParameterJdbcTemplate`. |
| `bean`       | Data only: `entity` (table rows), `request`, `response`, `model`. |
| `mapper`     | Row → entity and entity → response. |
| `marshaller` | Object ↔ JSON (`JsonMarshaller`) and the single error body (`ErrorMarshaller`). |
| `config`     | Properties, security (HS256 JWT), clock. |

A request always flows `controller → task → rules + repository → mapper → response`.

## What is simpler than the main backend

- State is stored, not rebuilt from events: `quotes`, `policies`, `policy_versions`,
  `cancellations`, and `premium_movements` (insert only).
- One schema and no read model: lists are SQL queries; the policy status for the
  day is computed in SQL with the same rule as `PolicyStatusRules`.
- No outbox, broker, Redis, idempotency keys or e-mail: login returns a token, a new
  user gets a temporary password in the response and must change it.
- Markets (EUR, USD, COP) come from `application.yml`.

## Run

```bash
# Same PostgreSQL as the main backend (docker compose up postgres)
DB_PASSWORD=... SIMPLE_ADMIN_PASSWORD=... SIMPLE_JWT_SECRET=... ./gradlew bootRun
```

On an empty `simple.users` table the user `admin` is created with
`SIMPLE_ADMIN_PASSWORD`. Swagger UI: http://localhost:8090/swagger-ui.html

## Endpoints

| Method | Path | Role |
|--------|------|------|
| POST | `/api/auth/login`, `/api/auth/password`; GET `/api/auth/me` | any |
| GET | `/api/markets` | any |
| POST | `/api/quotes`, `/api/quotes/{id}/issue` | AGENT, ADMIN |
| POST | `/api/quotes/simulations`; GET `/api/quotes`, `/api/quotes/{id}` | any |
| POST | `/api/quotes/{id}/approve`, `/api/quotes/{id}/reject` | UNDERWRITER, ADMIN |
| GET | `/api/policies`, `/api/policies/{id}`, `/api/policies/{id}/movements` | any |
| POST | `/api/policies/{id}/endorsements/simulations`, `/cancellations/simulations` | any |
| POST | `/api/policies/{id}/endorsements`, `/cancellations`, `/cancellations/withdrawal` | AGENT, ADMIN |
| GET, POST | `/api/users`, `/api/users/{id}/enable`, `/api/users/{id}/disable` | ADMIN |

## Tests

```bash
DOCKER_HOST="unix://$HOME/.colima/default/docker.sock" \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./gradlew test
```

Unit tests for the rules, and `ApiFlowTest` over HTTP against PostgreSQL
(Testcontainers): login, quote, review, issue, endorse, cancel, withdraw, roles,
temporary password and the error shape.
