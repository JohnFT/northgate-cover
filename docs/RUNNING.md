# Run and access each application

This guide explains how to start each application on its own, which URL each
one answers on, and how to use its Swagger page. For what each application
does, see [ARCHITECTURE.md](ARCHITECTURE.md).

## 1. All the URLs

| What | Docker preview (`./preview.sh`) | Local development (apps outside Docker) | EC2 deployment |
|---|---|---|---|
| Application (Angular) | http://127.0.0.1:4201 | http://localhost:4200 | `http://<elastic IP>` |
| Application on the simple backend | http://localhost:4202 | `BFF_BACKEND=simple` on the BFF | — |
| BFF Swagger | http://127.0.0.1:4201/api/docs | http://localhost:4200/api/docs | off |
| Main backend Swagger | http://127.0.0.1:8080/swagger-ui.html | http://localhost:8080/swagger-ui.html (after enabling it, see §4) | not reachable from the Internet |
| Main backend OpenAPI JSON | http://127.0.0.1:8080/v3/api-docs | http://localhost:8080/v3/api-docs | not reachable |
| Simple backend Swagger | http://127.0.0.1:8081/swagger-ui.html | http://localhost:8081/swagger-ui.html | not reachable |
| Simple backend OpenAPI JSON | http://127.0.0.1:8081/v3/api-docs | http://localhost:8081/v3/api-docs | not reachable |
| Main backend health | http://127.0.0.1:8080/actuator/health | http://localhost:8080/actuator/health | not reachable |
| Mailpit (emails) | http://127.0.0.1:8026 | http://localhost:8025 | http://127.0.0.1:8025 through an SSH tunnel ([guide](../deploy/ec2/README.md#step-11-test)) |
| Grafana (logs and metrics) | http://127.0.0.1:3001 with `./preview.sh observability` (user `admin`, `GRAFANA_PASSWORD`) | — | not deployed ([why](OBSERVABILITY.md#6-production)) |
| Prometheus metrics | http://127.0.0.1:8080/actuator/prometheus, :8081 likewise | `MANAGEMENT_ENDPOINTS=health,info,prometheus` | not exposed |
| RabbitMQ console | not published | http://localhost:15672 (user `northgate`, `RABBITMQ_PASSWORD`) | not published |
| PostgreSQL | not published | `localhost:5432`, database and user `northgate`, `DB_PASSWORD` | not published |

Sign in with `admin` (or `admin@northgate.test`; in local development, the
`ADMIN_BOOTSTRAP_USERNAME` you chose). The password is:

- preview: `grep '^PREVIEW_PASSWORD=' secrets/preview/.env`
- local development: the `ADMIN_BOOTSTRAP_PASSWORD` you put in `.env`
- EC2: `ssh -i ~/.ssh/northgate.pem ec2-user@$IP 'grep ADMIN_PASSWORD northgate/.env'`

In a deployment only the frontend (port 80) is public. The backends sit on the
private Docker network: that is the point of the BFF.

## 2. Everything at once with Docker

```sh
./preview.sh
```

This starts PostgreSQL, RabbitMQ, Redis, Mailpit, both backends and the
frontend, with every Swagger page turned on. Details in
[PREVIEW.md](../PREVIEW.md). `./preview.sh observability` also starts Grafana,
Loki, Alloy and Prometheus ([OBSERVABILITY.md](OBSERVABILITY.md)).

## 3. Each application on its own (local development)

### 3.1 Shared setup (once)

Requirements: Java 21, Node.js 24 or later, Docker.

```sh
cp .env.example .env
```

Fill in `.env` at the repository root. Every app reads this file
(`./gradlew bootRun` and `npm run dev` load it automatically):

| Variable | Needed by | Value |
|---|---|---|
| `DB_PASSWORD` | both backends, postgres | any local password |
| `RABBITMQ_PASSWORD` | both backends, rabbitmq | any local password |
| `REDIS_PASSWORD`, `BFF_REDIS_URL` | redis, frontend | same password in both (`redis://:<password>@127.0.0.1:6379`) |
| `JWT_SECRET` | main backend | `openssl rand -base64 48` |
| `SIMPLE_JWT_SECRET` | simple backend | `openssl rand -base64 48` |
| `BFF_SESSION_SECRET` | frontend | `openssl rand -base64 32` |
| `BFF_SERVICE_KEY` | frontend and both backends | `openssl rand -base64 32` (forgot-password flow) |
| `ADMIN_BOOTSTRAP_*` | main backend, first start only | `ADMIN_BOOTSTRAP_ENABLED=true` plus username, password, names and id number of the first admin ([details](../prueba/src/backend/docs/operations/administrator-bootstrap.md)) |
| `OUTBOX_PUBLISHER_ENABLED`, `PROJECTION_CONSUMERS_ENABLED` | main backend | `true`, otherwise queries never see new data |
| `OPENAPI_ENABLED`, `SWAGGER_UI_ENABLED` | main backend | `true` to get its Swagger page |
| `SIMPLE_SYNC_ENABLED` | both backends | `true` only when both run and should share data |

Full list: [CONFIGURATION.md](CONFIGURATION.md)

Then start the infrastructure:

```sh
docker compose up -d        # postgres 5432, rabbitmq 5672/15672, redis 6379, mailpit 1025/8025
```

Stop the preview first (`./preview.sh stop`): it uses ports 8080 and 8081 too.

### 3.2 Main backend (port 8080)

Needs PostgreSQL. RabbitMQ is needed for the asynchronous pipeline (outbox
publisher and projections) and for the sync.

```sh
cd prueba/src/backend
./gradlew bootRun
```

It is ready when `curl http://localhost:8080/actuator/health` answers
`{"status":"UP"}`. On the first start Flyway creates the `write_model` and
`read_model` schemas and the bootstrap creates the admin; then set
`ADMIN_BOOTSTRAP_ENABLED=false`.

### 3.3 Simple backend (port 8081)

Needs PostgreSQL and **the main backend's migrations** (it shares the users,
markets and policy number sequence in `write_model`): start the main backend
at least once before. RabbitMQ is only needed with `SIMPLE_SYNC_ENABLED=true`.

```sh
cd prueba/src/simple-backend
./gradlew bootRun
```

It is ready when http://localhost:8081/swagger-ui.html opens. Flyway creates
its own `simple` schema.

### 3.4 Frontend: Angular + BFF (port 4200)

Needs one backend running. Redis is optional in development: without
`BFF_REDIS_URL`, sessions live in memory and are lost on restart.

```sh
cd prueba/src/frontend
npm install
npm run dev                          # uses the main backend (BFF_BACKEND=current)
BFF_BACKEND=simple npm run dev       # uses the simple backend instead
```

`npm run dev` turns on the BFF Swagger and plain-HTTP cookies. Open
http://localhost:4200.

### 3.5 Tests of each application

Each one runs on its own (Docker needed for Testcontainers; with Colima see the
[README](../README.md#testing)):

```sh
(cd prueba/src/backend && ./gradlew test)
(cd prueba/src/simple-backend && ./gradlew test)
(cd prueba/src/frontend && npm run test:bff && npm test)
```

Browser tests of the main flows, with the preview running (`./preview.sh`):

```sh
prueba/tests/e2e/run-in-docker.sh                     # both backends + phone, same image and fonts as CI
prueba/tests/e2e/run-in-docker.sh --project simple    # only the simple backend
prueba/tests/e2e/run-in-docker.sh --grep @a11y        # accessibility scan (axe-core)
(cd prueba/tests/e2e && npm ci && npx playwright install chromium && npx playwright test)  # on the Mac, no screenshot checks
```

## 4. Using Swagger

### Main backend — `:8080/swagger-ui.html`

Off by default (`OPENAPI_ENABLED` and `SWAGGER_UI_ENABLED`); on in the preview.

1. Open the page. It fetches the CSRF cookie by itself.
2. **Authentication → POST /api/auth/login → Try it out**, body
   `{"username": "admin", "password": "<password>"}`, **Execute**.
3. The returned `accessToken` is applied automatically to every request
   (valid 15 minutes, lost on page reload).
4. Commands (`POST /api/quotes`, `/issue`, `/endorsements`...) also need an
   `Idempotency-Key` header: any new UUID per operation
   (`uuidgen` in a terminal).

### Simple backend — `:8081/swagger-ui.html`

On by default (the API is never public).

1. **GET /api/auth/csrf → Try it out → Execute**: sets the CSRF cookie.
2. **POST /api/auth/login**, same body as above, **Execute**.
3. Copy `accessToken` from the response, click **Authorize** (top right) and
   paste it.
4. `Idempotency-Key` is accepted but not required.

### BFF — `:4200/api/docs` (or `:4201/api/docs` in the preview)

This is the API the browser uses, with a session cookie instead of a token.

1. **GET /api/auth/csrf → Execute**.
2. **POST /api/auth/login → Execute**, same body. The browser keeps the session
   cookie and the page copies the CSRF token into `X-XSRF-TOKEN`.
3. **GET /api/auth/session** now returns your user; every other route works.

### Same thing with curl

```sh
curl -c jar -s -o /dev/null http://localhost:8080/api/auth/csrf
XSRF=$(awk '$6=="XSRF-TOKEN"{print $7}' jar)
curl -b jar -c jar -H "X-XSRF-TOKEN: $XSRF" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<password>"}' http://localhost:8080/api/auth/login
# use the accessToken: -H "Authorization: Bearer <token>"
```

Change the port to 8081 for the simple backend.

## 5. Static API contracts

Without running anything:

- Main backend OpenAPI: [YAML](../prueba/src/backend/docs/api/openapi.yaml),
  [JSON](../prueba/src/backend/docs/api/openapi.json). The simple backend's
  tests check its responses against this same file.
- BFF routes: [frontend README](../prueba/src/frontend/README.md#bff-endpoints-api)
  and the [FE ↔ BE contract](../prueba/especificacion/contrato-fe-be.md).
