# Northgate en Docker para desarrollo local

Desde la raíz del worktree, ejecuta `./preview.sh`. El primer arranque necesita Docker Compose, Java 21, Node 24 o posterior, npm y OpenSSL. Gradle y Angular compilan en el equipo local. Docker empaqueta los artefactos y ejecuta Spring Boot, Angular SSR con el BFF, PostgreSQL, RabbitMQ y Redis.

Abre [la aplicación](http://127.0.0.1:4201/login) (también sirve `localhost:4201`) con el usuario `admin` (o `admin@northgate.test`). Los correos que envía la vista previa, como las contraseñas temporales, se ven en [Mailpit](http://127.0.0.1:8026). Para consultar su contraseña local ejecuta `grep '^PREVIEW_PASSWORD=' secrets/preview/.env`. El administrador se crea al inicializar la base. Conserva la carpeta `secrets/preview` mientras conserves los volúmenes. Usa solo datos de prueba.

| Comando | Uso |
| --- | --- |
| `./preview.sh` | Compilar y aplicar cambios de código |
| `node preview-check.mjs` | Probar acceso, consultas, páginas SSR y cierre de sesión |
| `./preview.sh ps` | Ver el estado de los servicios |
| `./preview.sh logs --tail 80 backend` | Ver los últimos mensajes de Spring |
| `node preview-sync-check.mjs` | Probar la sincronización entre los dos backends |
| `./preview.sh logs --tail 80 simple-backend` | Ver los mensajes del backend simple |
| `./preview.sh stop` | Detener sin borrar datos |
| `./preview.sh start` | Reanudar sin recompilar |
| `./preview.sh down` | Retirar los contenedores y conservar los volúmenes |

## Backend simple y sincronización

La vista previa arranca también el backend simple en `127.0.0.1:8081`; el actual sigue en `127.0.0.1:8080`. Los dos comparten la base y tienen la sincronización activada (`SIMPLE_SYNC_ENABLED=true`): lo que se crea o cambia en uno aparece en el otro a través de RabbitMQ. Al arrancar, el backend simple copia antes las cotizaciones y pólizas que ya existían en el actual (reproduce su outbox; es idempotente, así que repetirlo no duplica nada) y después empieza a consumir los eventos nuevos. Para omitir la copia, arranca con `SIMPLE_SYNC_BACKFILL=false`.

`node preview-sync-check.mjs` crea una póliza en cada backend, comprueba que llega al otro y endosa cada una desde el lado contrario. Crea datos de prueba en cada ejecución.

La aplicación usa el backend actual. Para que el BFF use el simple, arranca con `BFF_BACKEND=simple ./preview.sh`.

Si cambian las dependencias de Angular, ejecuta `(cd prueba/src/frontend && npm ci)` antes de recompilar. El proyecto Compose se llama `northgate-codex` y solo publica los puertos 4201 (aplicación), 8026 (Mailpit), 8080 (backend actual) y 8081 (backend simple) en la interfaz local. Usa HTTP y cookies de desarrollo. No lo expongas a Internet.
