# Northgate Cover

## Resumen

Solución al ejercicio «Small Business Policies». Un agente puede cotizar un negocio, emitir una póliza anual, modificar el valor asegurado y consultar los movimientos de prima. El mercado predeterminado usa EUR. Las cotizaciones que superan el umbral de riesgo requieren aprobación.

## Estructura

```text
prueba/especificacion/   especificación previa a la implementación
prueba/src/backend/      API Spring Boot (Java 21, Gradle)
prueba/src/frontend/     SPA Angular con SSR y BFF Express
prueba/tests/            índice de suites y casos manuales
```

En la raíz quedan la infraestructura local (`docker-compose.yml`, `preview.sh` con su carpeta `preview/`), `deploy/aws/` y `.env.example`.

## Arquitectura

```text
Navegador (Angular) → Express (BFF y SSR) → Spring Boot → PostgreSQL
                          ↕                                ↓ outbox
                        Redis                           RabbitMQ
                                                           ↓
Consultas de Spring Boot ← modelo de lectura en PostgreSQL ← consumidores
```

El backend es un monolito modular. Cada comando de negocio guarda el cambio, la auditoría y los eventos en una transacción. Los consumidores actualizan las consultas de forma asíncrona.

## Requisitos y cómo ejecutar

Para la [vista previa aislada](PREVIEW.md) basta con Docker (Compose v2) y OpenSSL; para desarrollar fuera de Docker, Java 21 y Node.js 24 o posterior. Desde la raíz ejecuta `./preview.sh`.

```sh
./preview.sh
./preview.sh ps
grep '^PREVIEW_PASSWORD=' secrets/preview/.env
```

Entra en [la aplicación](http://127.0.0.1:4201/login) como `admin` con la contraseña local del último comando. Consulta los correos en [Mailpit](http://127.0.0.1:8026). Usa datos ficticios y conserva los secretos mientras mantengas los volúmenes. Ejecuta `./preview.sh stop` para detener y `./preview.sh start` para reanudar.

El script construye las imágenes en Docker con [preview/compose.yaml](preview/compose.yaml); las mismas imágenes se [despliegan en AWS](deploy/aws/README.md). Para desarrollar fuera de Docker:

1. Copia `.env.example` a `.env` y rellena los secretos (`openssl rand -base64 48`).
2. Ejecuta `docker compose up -d`. [docker-compose.yml](docker-compose.yml) levanta PostgreSQL, RabbitMQ, Redis y Mailpit.
3. En `prueba/src/backend` y `prueba/src/simple-backend`, ejecuta `./gradlew bootRun`.
4. En `prueba/src/frontend`, ejecuta `npm run dev`.

Los tres leen el mismo `.env`. Si la vista previa está activa, ocupa los puertos 8080 y 8081: detenla antes con `./preview.sh stop`. Consulta la [guía del frontend](prueba/src/frontend/README.md) y la [guía del backend](prueba/src/backend/docs/testing.md).

## Tests

Mantén Docker activo para Testcontainers. Con Colima, configura `DOCKER_HOST` con el socket de tu perfil de Colima. Para el perfil predeterminado usa lo siguiente.

```sh
export DOCKER_HOST="unix://$HOME/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

Ejecuta cada suite desde su módulo.

```sh
(cd prueba/src/backend && ./gradlew test)
(cd prueba/src/frontend && npm ci && npm test)
(cd prueba/src/frontend && npm run test:bff)
```

Con la vista previa activa, `node preview/check.mjs` comprueba acceso, consultas, SSR y cierre de sesión. Sigue también los [casos manuales](prueba/tests/casos-manuales.md). El [índice de tests](prueba/tests/) indica dónde está cada suite.

## Especificación

El [índice de la especificación](prueba/especificacion/) reúne alcance, criterios con pruebas, supuestos y contrato HTTP.

## Decisiones y trade-offs

Los [ADR](prueba/src/backend/docs/adr/) explican la sesión, idempotencia, proyecciones, eventos y BFF. Separar escrituras y consultas facilita reconstruir vistas, pero añade latencia y exige operar el publicador y los consumidores. El BFF mantiene los tokens fuera del navegador a cambio de depender de Redis.

## Limitaciones / pendientes

La vista previa usa HTTP y cookies de desarrollo. No debe exponerse a Internet. Quedan por verificar la carga y la publicación concurrente desde varias JVM. Los [criterios](prueba/especificacion/criterios-aceptacion.md) identifican los casos sin cobertura automática.

## Uso de IA

La [declaración de uso de IA](prueba/especificacion/uso-ia.md) distingue decisiones, aportes, comprobaciones y correcciones.
