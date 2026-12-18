# Northgate en Docker para desarrollo local

Desde la raíz del worktree, ejecuta `./preview.sh`. Solo necesita Docker con Compose v2 y OpenSSL: cada imagen compila su propio código (Gradle y Angular corren dentro de Docker), así que el primer arranque tarda unos minutos y los siguientes reutilizan la caché. Docker ejecuta Spring Boot, Angular SSR con el BFF, PostgreSQL, RabbitMQ y Redis.

Abre [la aplicación](http://127.0.0.1:4201/login) (también sirve `localhost:4201`) con el usuario `admin` (o `admin@northgate.test`). Los correos que envía la vista previa, como las contraseñas temporales, se ven en [Mailpit](http://127.0.0.1:8026). Para consultar su contraseña local ejecuta `grep '^PREVIEW_PASSWORD=' secrets/preview/.env`. El administrador se crea al inicializar la base. Conserva la carpeta `secrets/preview` mientras conserves los volúmenes. Usa solo datos de prueba.

| Comando | Uso |
| --- | --- |
| `./preview.sh` | Compilar y aplicar cambios de código |
| `node preview/check.mjs` | Probar acceso, consultas, páginas SSR y cierre de sesión |
| `./preview.sh ps` | Ver el estado de los servicios |
| `./preview.sh logs --tail 80 backend` | Ver los últimos mensajes de Spring |
| `node preview/sync-check.mjs` | Probar la sincronización entre los dos backends |
| `./preview.sh logs --tail 80 simple-backend` | Ver los mensajes del backend simple |
| `./preview.sh stop` | Detener sin borrar datos |
| `./preview.sh start` | Reanudar sin recompilar |
| `./preview.sh down` | Retirar los contenedores y conservar los volúmenes |

## Backend simple y sincronización

La vista previa arranca también el backend simple en `127.0.0.1:8081`; el actual sigue en `127.0.0.1:8080`. Los dos comparten la base y tienen la sincronización activada (`SIMPLE_SYNC_ENABLED=true`): lo que se crea o cambia en uno aparece en el otro a través de RabbitMQ. Al arrancar, el backend simple copia antes las cotizaciones y pólizas que ya existían en el actual (reproduce su outbox; es idempotente, así que repetirlo no duplica nada) y después empieza a consumir los eventos nuevos. Para omitir la copia, arranca con `SIMPLE_SYNC_BACKFILL=false`.

`node preview/sync-check.mjs` crea una póliza en cada backend, comprueba que llega al otro y endosa cada una desde el lado contrario. Crea datos de prueba en cada ejecución.

La aplicación usa el backend actual. Para que el BFF use el simple, arranca con `BFF_BACKEND=simple ./preview.sh`.

El proyecto Compose se llama `northgate-preview` y solo publica los puertos 4201 (aplicación), 8026 (Mailpit), 8080 (backend actual) y 8081 (backend simple) en la interfaz local. Hasta el 2026-12-18 se llamaba `northgate-codex`: sus volúmenes antiguos ya no se usan y se borran con `docker volume rm northgate-codex_database northgate-codex_broker`. Usa HTTP y cookies de desarrollo. No lo expongas a Internet.

## Variables de la vista previa

`./preview.sh` genera `secrets/preview/.env` la primera vez (ignorado por git), con un comentario por variable. Nunca cambia un valor ya creado; si falta alguna, la añade. Las imágenes son las mismas de AWS: solo cambian estas variables.

| Variable | Servicio | Para qué |
| --- | --- | --- |
| `JWT_SECRET` | backend | Clave HS256 que firma y verifica sus tokens de acceso |
| `SIMPLE_JWT_SECRET` | simple-backend | Clave HS256 de los tokens del backend simple |
| `BFF_SESSION_SECRET` | frontend (BFF) | Cifra la cookie de sesión del navegador |
| `BFF_SERVICE_KEY` | frontend y ambos backends | Clave compartida del BFF (`X-Service-Key`) |
| `DB_PASSWORD` | postgres y ambos backends | Contraseña de PostgreSQL |
| `RABBITMQ_PASSWORD` | rabbitmq y ambos backends | Contraseña de RabbitMQ |
| `REDIS_PASSWORD` | redis y frontend | Contraseña de Redis (sesiones del BFF) |
| `PREVIEW_PASSWORD` | backend | Contraseña del usuario `admin` |

Los tokens se firman con un secreto (HS256): ya no hay claves RSA ni archivos `.pem`. Cada secreto JWT debe tener al menos 32 bytes (`openssl rand -base64 48`); el backend no arranca sin `JWT_SECRET`. Cambiarlo invalida los tokens de acceso en curso y el BFF los renueva con el refresh token. El resto de valores (URLs, puertos, `AUTH_COOKIE_SECURE=false`...) están fijos en `preview/compose.yaml`, agrupados bajo `# Fixed preview settings`.

## Desplegar en AWS

Las mismas imágenes se despliegan en AWS. Hay dos guías:

- [deploy/ec2/README.md](deploy/ec2/README.md): una sola máquina, unos USD 30 al mes, paso a paso.
- [deploy/aws/README.md](deploy/aws/README.md): ECS Fargate, para producción.
