# Deploy on AWS (ECS Fargate)

> **Low-cost option (~USD 17–30 a month):** the whole stack on one EC2 machine.
> See [../ec2/README.md](../ec2/README.md). This guide describes the production
> option with ECS Fargate (~USD 150–200 a month).

Each service has its multi-stage `Dockerfile` next to its code; the header of
each one lists the variables it needs. They are the same images `./preview.sh`
uses.

| Image | Code | Port | Public? |
| --- | --- | --- | --- |
| `northgate-frontend` (Angular SSR + BFF) | `prueba/src/frontend` | 4000 | Yes, behind an ALB with HTTPS |
| `northgate-backend` | `prueba/src/backend` | 8080 | No, private subnet |
| `northgate-simple-backend` | `prueba/src/simple-backend` | 8081 | No, private subnet |

## 1. Managed infrastructure

- **RDS PostgreSQL 17**: database `northgate`, user `northgate`. `DB_URL` with
  `sslmode=require`.
- **Amazon MQ (RabbitMQ)**: port 5671 with TLS (`RABBITMQ_SSL_ENABLED=true`),
  vhost `northgate`.
- **ElastiCache Redis** with TLS and a password:
  `BFF_REDIS_URL=rediss://:password@host:6379`.
- **SES SMTP** for emails:
  `BFF_SMTP_URL=smtps://user:password@email-smtp.<region>.amazonaws.com:465`.
- **ECS Service Connect or Cloud Map** so the frontend reaches
  `backend.northgate.local:8080` and `simple-backend.northgate.local:8081`.

## 2. Secrets

One JSON secret in Secrets Manager, `northgate/prod`, with these keys (each one
from `openssl rand -base64 48` or the service's password):

`DB_PASSWORD`, `RABBITMQ_PASSWORD`, `JWT_SECRET`, `SIMPLE_JWT_SECRET`,
`BFF_SERVICE_KEY`, `BFF_SESSION_SECRET` (`openssl rand -base64 32`),
`BFF_REDIS_URL`, `BFF_SMTP_URL`.

Tokens are signed with HS256: `JWT_SECRET` and `SIMPLE_JWT_SECRET` must be at
least 32 bytes and the backends do not start without them. The
`ecsTaskExecutionRole` needs `secretsmanager:GetSecretValue` on that secret.

## 3. Build and push the images

```sh
AWS_REGION=eu-west-1 ./deploy/aws/push-images.sh        # tag = current commit
```

It builds for `linux/amd64`, creates the ECR repositories if missing and pushes
the three images.

## 4. Task definitions

`backend.task.json`, `simple-backend.task.json` and `frontend.task.json` are
templates: replace `ACCOUNT`, `REGION`, `TAG`, `RDS_ENDPOINT`, the Amazon MQ
host and `APP_DOMAIN`, then register them:

```sh
aws ecs register-task-definition --cli-input-json file://deploy/aws/backend.task.json
```

Before the first deployment, create the log groups. The standard execution
role can write to CloudWatch but cannot create groups:

```sh
for f in backend simple-backend frontend; do aws logs create-log-group --log-group-name /ecs/northgate-$f; done
```

Then create one ECS service per task. Start the main backend first, because it
migrates the shared schema, then the simple backend and the frontend. The ALB
targets the frontend's port 4000 with a health check on `/api/auth/csrf`.

Already configured:

- Secure cookies (`AUTH_COOKIE_SECURE`, `BFF_COOKIE_SECURE`).
- `BFF_TRUST_PROXY=1` behind the ALB.
- JSON logs for CloudWatch (`LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`).
- Graceful shutdown: Spring does it by default and `stopTimeout` is 40 s.

## 5. First administrator

On the first deployment, add `ADMIN_BOOTSTRAP_ENABLED=true` and the
`ADMIN_BOOTSTRAP_*` variables to the backend (see `.env.example`; the password
as a secret). Once the administrator exists, remove them and redeploy.
