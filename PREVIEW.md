# Northgate in Docker for local development

From the repository root, run `./preview.sh`. It only needs Docker with
Compose v2 and OpenSSL: each image compiles its own code (Gradle and Angular
run inside Docker), so the first start takes a few minutes and later ones reuse
the cache. Docker runs both Spring Boot backends, Angular SSR with the BFF,
PostgreSQL, RabbitMQ, Redis and Mailpit.

Open [the application](http://127.0.0.1:4201/login) (`localhost:4201` works
too) with the user `admin` (or `admin@northgate.test`). Emails sent by the
preview, such as temporary passwords, appear in
[Mailpit](http://127.0.0.1:8026). To read the admin's local password, run
`grep '^PREVIEW_PASSWORD=' secrets/preview/.env`. The administrator is created
when the database is initialized. Keep the `secrets/preview` folder as long as
you keep the volumes. Use test data only.

| Command | Use |
| --- | --- |
| `./preview.sh` | Build and apply code changes |
| `node preview/check.mjs` | Test sign-in, queries, SSR pages and sign-out |
| `./preview.sh ps` | Show the service status |
| `./preview.sh logs --tail 80 backend` | Show the last Spring log lines |
| `node preview/sync-check.mjs` | Test the sync between the two backends |
| `./preview.sh logs --tail 80 simple-backend` | Show the simple backend's log lines |
| `./preview.sh stop` | Stop without deleting data |
| `./preview.sh start` | Resume without rebuilding |
| `./preview.sh down` | Remove the containers and keep the volumes |

| Swagger UI | URL |
| --- | --- |
| BFF | http://127.0.0.1:4201/api/docs |
| Main backend | http://127.0.0.1:8080/swagger-ui.html |
| Simple backend | http://127.0.0.1:8081/swagger-ui.html |

How to sign in from each one: [docs/RUNNING.md](docs/RUNNING.md#4-using-swagger).

## Simple backend and sync

The preview also starts the simple backend on `127.0.0.1:8081`; the main one
stays on `127.0.0.1:8080`. Both share the database and have the sync turned on
(`SIMPLE_SYNC_ENABLED=true`): what is created or changed in one appears in the
other through RabbitMQ. On startup the simple backend first copies the quotes
and policies that already exist in the main one (it replays its outbox; this is
idempotent, so repeating it duplicates nothing) and then starts consuming new
events. To skip the copy, start with `SIMPLE_SYNC_BACKFILL=false`.

`node preview/sync-check.mjs` creates a policy in each backend, checks that it
reaches the other one and endorses each one from the opposite side. It creates
test data on every run.

The application on :4201 uses the main backend. The same application on the
simple backend runs at [localhost:4202](http://localhost:4202/login): open it
as `localhost` and :4201 as `127.0.0.1`, because a browser shares cookies
between ports of the same host and each one needs its own session. To make
:4201 use the simple backend as well, start with `BFF_BACKEND=simple ./preview.sh`. Why there are two backends is
explained in the [README](README.md#why-two-backends).

The Compose project is called `northgate-preview` and only publishes ports 4201
(application), 4202 (application on the simple backend), 8026 (Mailpit), 8080 (main backend) and 8081 (simple backend) on
the local interface. Until 2026-12-18 it was called `northgate-codex`: its old
volumes are no longer used and can be removed with
`docker volume rm northgate-codex_database northgate-codex_broker`. It uses
HTTP and development cookies. Do not expose it to the Internet.

## Preview variables

`./preview.sh` generates `secrets/preview/.env` the first time (git-ignored),
with a comment per variable. It never changes a value that already exists; if
one is missing, it adds it. The images are the same as in AWS: only these
variables change.

| Variable | Service | Purpose |
| --- | --- | --- |
| `JWT_SECRET` | backend | HS256 key that signs and verifies its access tokens |
| `SIMPLE_JWT_SECRET` | simple-backend | HS256 key for the simple backend's tokens |
| `BFF_SESSION_SECRET` | frontend (BFF) | Encrypts the browser session |
| `BFF_SERVICE_KEY` | frontend and both backends | Shared key of the BFF (`X-Service-Key`) |
| `DB_PASSWORD` | postgres and both backends | PostgreSQL password |
| `RABBITMQ_PASSWORD` | rabbitmq and both backends | RabbitMQ password |
| `REDIS_PASSWORD` | redis and frontend | Redis password (BFF sessions) |
| `PREVIEW_PASSWORD` | backend | Password of the `admin` user |

Tokens are signed with a secret (HS256): there are no RSA keys or `.pem` files.
Each JWT secret must be at least 32 bytes (`openssl rand -base64 48`); the
backend does not start without `JWT_SECRET`. Changing it invalidates the
current access tokens and the BFF renews them with the refresh token. The other
values (URLs, ports, `AUTH_COOKIE_SECURE=false`...) are fixed in
`preview/compose.yaml`, grouped under `# Fixed preview settings`.

## Deploy to AWS

The same images are deployed to AWS. There are two guides:

- [deploy/ec2/README.md](deploy/ec2/README.md): one machine, about USD 30 a
  month, step by step.
- [deploy/aws/README.md](deploy/aws/README.md): ECS Fargate, for production.
