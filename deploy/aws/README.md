# Despliegue en AWS (ECS Fargate)

> **Opción económica (~USD 30 al mes):** toda la pila en una sola EC2. Ver [../ec2/README.md](../ec2/README.md). Esta guía describe la opción de producción con ECS Fargate (~USD 150-200 al mes).

Cada servicio tiene su `Dockerfile` multi-etapa junto a su código; la cabecera de cada uno lista las variables que necesita. Son las mismas imágenes que usa `./preview.sh`.

| Imagen | Código | Puerto | ¿Público? |
| --- | --- | --- | --- |
| `northgate-frontend` (Angular SSR + BFF) | `prueba/src/frontend` | 4000 | Sí, detrás de un ALB con HTTPS |
| `northgate-backend` | `prueba/src/backend` | 8080 | No, subred privada |
| `northgate-simple-backend` | `prueba/src/simple-backend` | 8081 | No, subred privada |

## 1. Infraestructura gestionada

- **RDS PostgreSQL 17**: base `northgate`, usuario `northgate`. `DB_URL` con `sslmode=require`.
- **Amazon MQ (RabbitMQ)**: puerto 5671 con TLS (`RABBITMQ_SSL_ENABLED=true`), vhost `northgate`.
- **ElastiCache Redis** con TLS y contraseña: `BFF_REDIS_URL=rediss://:contraseña@host:6379`.
- **SES SMTP** para los correos: `BFF_SMTP_URL=smtps://usuario:contraseña@email-smtp.<región>.amazonaws.com:465`.
- **ECS Service Connect o Cloud Map** para que el frontend llegue a `backend.northgate.local:8080` y `simple-backend.northgate.local:8081`.

## 2. Secretos

Un secreto JSON en Secrets Manager, `northgate/prod`, con estas claves (cada una con `openssl rand -base64 48` o la contraseña del servicio):

`DB_PASSWORD`, `RABBITMQ_PASSWORD`, `JWT_SECRET`, `SIMPLE_JWT_SECRET`, `BFF_SERVICE_KEY`, `BFF_SESSION_SECRET` (`openssl rand -base64 32`), `BFF_REDIS_URL`, `BFF_SMTP_URL`.

Los tokens se firman con HS256: `JWT_SECRET` y `SIMPLE_JWT_SECRET` deben tener al menos 32 bytes y los backends no arrancan sin ellos. El rol `ecsTaskExecutionRole` necesita `secretsmanager:GetSecretValue` sobre ese secreto.

## 3. Construir y subir las imágenes

```sh
AWS_REGION=eu-west-1 ./deploy/aws/push-images.sh        # etiqueta = commit actual
```

Construye para `linux/amd64`, crea los repositorios ECR si faltan y sube las tres imágenes.

## 4. Definiciones de tarea

`backend.task.json`, `simple-backend.task.json` y `frontend.task.json` son plantillas: sustituye `ACCOUNT`, `REGION`, `TAG`, `RDS_ENDPOINT`, el host de Amazon MQ y `APP_DOMAIN`, y regístralas:

```sh
aws ecs register-task-definition --cli-input-json file://deploy/aws/backend.task.json
```

Antes del primer despliegue, crea los grupos de logs. El rol de ejecución estándar puede escribir en CloudWatch, pero no crear grupos:

```sh
for f in backend simple-backend frontend; do aws logs create-log-group --log-group-name /ecs/northgate-$f; done
```

Luego crea un servicio ECS por tarea. Arranca primero el backend, porque migra el esquema compartido, y después el simple y el frontend. El ALB apunta al puerto 4000 del frontend con health check en `/api/auth/csrf`.

Ya vienen configurados:

- Cookies seguras (`AUTH_COOKIE_SECURE`, `BFF_COOKIE_SECURE`).
- `BFF_TRUST_PROXY=1` detrás del ALB.
- Logs JSON para CloudWatch (`LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`).
- Apagado ordenado: Spring lo hace por defecto y `stopTimeout` es 40 s.

## 5. Primer administrador

En el primer despliegue añade al backend `ADMIN_BOOTSTRAP_ENABLED=true` y las variables `ADMIN_BOOTSTRAP_*` (ver `.env.example`; la contraseña como secreto). Cuando el administrador exista, quítalas y vuelve a desplegar.
