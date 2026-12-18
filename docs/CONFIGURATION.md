# Environment variables

- **Local development.** Copy [`.env.example`](../.env.example) to `.env` at the repository root.
  Both backends load it with `./gradlew bootRun`, and the frontend with `npm run dev`.
  The root `docker-compose.yml` reads the database and RabbitMQ settings (`DB_*`, `RABBITMQ_*`) listed under infrastructure, plus `REDIS_PASSWORD`.
- **Docker preview.** `preview.sh` generates `secrets/preview/.env` for `preview/compose.yaml`. Never edit it by hand.
- **EC2.** `deploy/ec2/make-env.sh` creates `~/northgate/.env` on the server.
  [Steps 16–20](../deploy/ec2/README.md) add `COMPOSE_PROFILES` and `GRAFANA_CLOUD_*`, update `PUBLIC_URL` and set `SITE_ADDRESS` and `COOKIE_SECURE`, and add `ANALYTICS_*`. Step 19 schedules disk backups in AWS. Step 20 sets `SMTP_URL` and `MAIL_FROM` for real email.

[`deploy/ec2/compose.yaml`](../deploy/ec2/compose.yaml) maps `ADMIN_PASSWORD` to `ADMIN_BOOTSTRAP_PASSWORD`,
`COOKIE_SECURE` to both `AUTH_COOKIE_SECURE` and `BFF_COOKIE_SECURE`, and `PUBLIC_URL` to `BFF_PUBLIC_ORIGINS`.

Defaults apply when a variable is unset. The template and Compose files can override them.
**Secret** values must stay out of version control. See [RUNNING.md](RUNNING.md) for setup and key generation.

## Main backend

| Variable | Default | Required? | What it does |
|---|---|---|---|
| `DB_URL` | `jdbc:postgresql://127.0.0.1:5432/northgate?sslmode=disable` | No | JDBC connection |
| `DB_POOL_MAX_SIZE` | `10` | No | Maximum connections |
| `DB_POOL_MIN_IDLE` | `2` | No | Minimum idle connections |
| `JWT_SECRET` | Empty | Yes | **Secret.** HS256 signing key (32+ bytes) |
| `DB_USERNAME` | `northgate` | No | PostgreSQL user |
| `DB_PASSWORD` | Unset | Yes | **Secret.** PostgreSQL password |
| `RABBITMQ_HOST` | `127.0.0.1` | No | Broker host |
| `RABBITMQ_PORT` | `5672` | No | AMQP port |
| `RABBITMQ_USER` | `northgate` | No | Broker user |
| `RABBITMQ_PASSWORD` | Unset | Yes | **Secret.** Broker password |
| `RABBITMQ_VHOST` | `northgate` | No | Virtual host |
| `RABBITMQ_SSL_ENABLED` | `false` | No | Use TLS for AMQP |
| `BFF_SERVICE_KEY` | Empty | Password reset | **Secret.** Shared key for issuing temporary passwords (32+ characters) |
| `AUTH_COOKIE_SECURE` | `true` | No | Send the refresh cookie over HTTPS only |
| `SIMPLE_SYNC_ENABLED` | `false` | No | Sync changes between the two backends |
| `ADMIN_BOOTSTRAP_ENABLED` | `false` | No | Create the first administrator on startup |
| `ADMIN_BOOTSTRAP_USERNAME` | Empty | Bootstrap | Administrator login |
| `ADMIN_BOOTSTRAP_EMAIL` | Empty | No | Alternative login |
| `ADMIN_BOOTSTRAP_PASSWORD` | Empty | Bootstrap | **Secret.** Initial password |
| `ADMIN_BOOTSTRAP_FIRST_NAME` | Empty | Bootstrap | Given name |
| `ADMIN_BOOTSTRAP_LAST_NAME` | Empty | Bootstrap | Family name |
| `ADMIN_BOOTSTRAP_ID_NUMBER` | Empty | Bootstrap | Identification number |
| `OUTBOX_PUBLISHER_ENABLED` | `false` | No | Publish outbox events to RabbitMQ |
| `OUTBOX_PUBLISHER_MAX_ATTEMPTS` | `10` | No | Attempts before marking a message failed |
| `OUTBOX_PUBLISHER_INITIAL_RETRY_DELAY` | `1s` | No | First retry delay |
| `OUTBOX_PUBLISHER_MAX_RETRY_DELAY` | `60s` | No | Maximum retry delay |
| `PROJECTION_CONSUMERS_ENABLED` | `false` | No | Update the query read model from events |
| `PROJECTION_CONSUMER_MAX_ATTEMPTS` | `5` | No | Attempts before dead-lettering (1–20) |
| `PROJECTION_CONSUMER_INITIAL_BACKOFF` | `500ms` | No | First consumer retry delay |
| `PROJECTION_CONSUMER_MAX_BACKOFF` | `8s` | No | Maximum consumer retry delay |
| `MANAGEMENT_ENDPOINTS` | `health,info` | No | Actuator endpoints exposed over HTTP |
| `OPENAPI_ENABLED` | `false` | No | Serve the OpenAPI description |
| `SWAGGER_UI_ENABLED` | `false` | No | Serve Swagger UI |

## Simple backend

| Variable | Default | Required? | What it does |
|---|---|---|---|
| `SIMPLE_PORT` | `8081` | No | HTTP port |
| `SIMPLE_DB_URL` | `jdbc:postgresql://localhost:5432/northgate` | No | JDBC connection |
| `SIMPLE_JWT_SECRET` | Empty | Yes | **Secret.** Independent signing key (32+ bytes) |
| `SIMPLE_POLICY_NUMBER_SEQUENCE` | `write_model.policy_number_seq` | No | Allocate policy numbers from this sequence |
| `SIMPLE_SYNC_BACKFILL` | `true` | No | Backfill existing data at startup when sync is enabled |
| `DB_USERNAME` | `northgate` | No | PostgreSQL user |
| `DB_PASSWORD` | Empty | With authentication | **Secret.** PostgreSQL password |
| `RABBITMQ_HOST` | `127.0.0.1` | No | Broker host |
| `RABBITMQ_PORT` | `5672` | No | AMQP port |
| `RABBITMQ_USER` | `northgate` | No | Broker user |
| `RABBITMQ_PASSWORD` | Empty | With authentication | **Secret.** Broker password |
| `RABBITMQ_VHOST` | `northgate` | No | Virtual host |
| `RABBITMQ_SSL_ENABLED` | `false` | No | Use TLS for AMQP |
| `BFF_SERVICE_KEY` | Empty | Password reset | **Secret.** Shared key for issuing temporary passwords (32+ characters) |
| `AUTH_COOKIE_SECURE` | `true` | No | Send the refresh cookie over HTTPS only |
| `SIMPLE_SYNC_ENABLED` | `false` | No | Sync changes between the two backends |
| `MANAGEMENT_ENDPOINTS` | `health` | No | Actuator endpoints exposed over HTTP |
| `OPENAPI_ENABLED` | `true` | No | Serve the OpenAPI description |
| `SWAGGER_UI_ENABLED` | `true` | No | Serve Swagger UI |

## BFF and frontend

| Variable | Default | Required? | What it does |
|---|---|---|---|
| `PORT` | `4000` | No | Standalone SSR and BFF HTTP port |
| `NODE_ENV` | Unset | No | `production` requires a session key and SMTP |
| `pm_id` | Unset | No | PM2 process ID, also starts the listener under PM2 |
| `BFF_PUBLIC_ORIGINS` | `http://localhost:4200,http://localhost:4000` | No | Allowed origins for writes and hosts for SSR |
| `BFF_TRUST_PROXY` | `false` | No | Express proxy trust setting for forwarded headers |
| `BFF_COOKIE_SECURE` | `true` | No | HTTPS-only session cookie (`npm run dev` forces `false`) |
| `BFF_SWAGGER_ENABLED` | `false` | No | Serve `/api/docs` (`npm run dev` forces `true`) |
| `BFF_BACKEND` | `current` | No | Select `current` or `simple` |
| `BFF_BACKEND_URL` | `http://127.0.0.1:8080` | No | Main backend base URL |
| `BFF_SIMPLE_BACKEND_URL` | `http://127.0.0.1:8081` | No | Simple backend base URL |
| `BFF_REDIS_URL` | Unset | No | **Secret.** Session and refresh lock store. Unset uses memory for one instance |
| `BFF_SESSION_SECRET` | Generated | Production | **Secret.** Base64 key (32+ bytes) for CSRF and session encryption. Ephemeral in development if unset |
| `BFF_SERVICE_KEY` | Unset | Password reset | **Secret.** Shared key for issuing temporary passwords (32+ characters) |
| `BFF_SMTP_URL` | Unset | Production | **Secret.** Mail transport. Unset prints emails to the console |
| `BFF_MAIL_FROM` | `Northgate Cover <no-reply@northgate.local>` | No | Sender address |
| `BFF_DEFAULT_LOCALE` | `es` | No | Fallback language (`es` or `en`) |
| `BFF_CURRENCY` | `EUR` | No | Three-letter quotation currency. Match the backend market |
| `LOG_FORMAT` | Unset | No | `json` logs one line per API request |
| `ANALYTICS_UMAMI_WEBSITE_ID` | Unset | No | Enable Umami with the website UUID |
| `ANALYTICS_UMAMI_SCRIPT_URL` | `https://cloud.umami.is/script.js` | No | Umami script location. EC2 Compose does not forward this override |
| `ANALYTICS_CONTENTSQUARE_TAG_ID` | Unset | No | Enable Contentsquare with the tag ID |
| `ANALYTICS_HOTJAR_SITE_ID` | Unset | No | Enable Hotjar with the site ID |

Leave analytics unset locally or development visits are counted.

## Infrastructure containers

| Variable | Default | Required? | What it does |
|---|---|---|---|
| `DB_NAME` | `northgate` | No | Initial PostgreSQL database |
| `DB_USERNAME` | `northgate` | No | PostgreSQL user |
| `DB_PASSWORD` | Unset | Yes | **Secret.** PostgreSQL password |
| `RABBITMQ_USER` | `northgate` | No | Broker user |
| `RABBITMQ_PASSWORD` | Unset | Yes | **Secret.** Broker password |
| `RABBITMQ_VHOST` | `northgate` | No | Virtual host |
| `REDIS_PASSWORD` | Unset | Yes | **Secret.** Redis password. Use the same password in `BFF_REDIS_URL` |
| `PREVIEW_PASSWORD` | Generated | Preview | **Secret.** Preview administrator password |
| `GRAFANA_PASSWORD` | Generated | Preview | **Secret.** Preview Grafana administrator password |

## EC2 server only

| Variable | Default | Required? | What it does |
|---|---|---|---|
| `REGISTRY` | Unset | Yes | Container registry path |
| `TAG` | Unset | Yes | Image tag for all three apps |
| `ADMIN_PASSWORD` | Generated | Yes | **Secret.** Initial administrator password |
| `PUBLIC_URL` | Unset | Yes | Public origin for the BFF and HTTP redirects |
| `SITE_ADDRESS` | `:80` | No | Caddy listen address or domain |
| `COOKIE_SECURE` | `false` | No | Set to `true` with HTTPS for both backends and the BFF |
| `SMTP_URL` | `smtp://mailpit:1025` | No | **Secret.** Maps to `BFF_SMTP_URL` for email delivery |
| `MAIL_FROM` | `Northgate Cover <no-reply@northgate.test>` | No | Sender name and address, mapped to `BFF_MAIL_FROM` |
| `COMPOSE_PROFILES` | Unset | No | `grafana-cloud` starts Alloy |
| `GRAFANA_CLOUD_LOGS_URL` | Empty | Grafana Cloud | Loki push endpoint |
| `GRAFANA_CLOUD_LOGS_USER` | Empty | Grafana Cloud | Loki user ID |
| `GRAFANA_CLOUD_METRICS_URL` | Empty | Grafana Cloud | Prometheus remote write endpoint |
| `GRAFANA_CLOUD_METRICS_USER` | Empty | Grafana Cloud | Prometheus user ID |
| `GRAFANA_CLOUD_TOKEN` | Empty | Grafana Cloud | **Secret.** Token for writing logs and metrics |

## Adding a variable

1. Read it in the source with a default.
2. Add it to `.env.example` without real secrets.
3. Pass it through `deploy/ec2/compose.yaml` if production needs it.
4. Document it in the relevant table here.
