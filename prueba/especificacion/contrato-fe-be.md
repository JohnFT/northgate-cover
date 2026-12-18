# Contrato FE ↔ BE

El navegador usa el [BFF Express](../src/frontend/src/api/bff/) con cookie de sesión y protección CSRF. Express gestiona los tokens y envía Bearer a Spring cuando corresponde. Véanse Swagger del BFF en [`/api/docs`](http://localhost:4200/api/docs) durante desarrollo y OpenAPI de Spring en [YAML](../src/backend/docs/api/openapi.yaml) o [JSON](../src/backend/docs/api/openapi.json) para campos obligatorios, tipos y estados.

## Rutas

Ambas columnas omiten el prefijo `/api`. «Igual» conserva método y ruta, sustituyendo los parámetros por sus valores. Las alternativas entre llaves representan rutas distintas. Una página incluye `content, page, size, totalElements, totalPages`.

| BFF | Spring | Entrada → salida visible para el navegador |
|---|---|---|
| GET auth/csrf | Local, Express obtiene aparte GET auth/csrf | Sin cuerpo → cookie CSRF, 204 |
| POST auth/login | Igual y GET auth/me | username, password → sesión y perfil |
| GET auth/session | Sesión del BFF | Cookie → usuario, roles y permisos |
| POST auth/logout | Igual | Sesión → cierre, 204 |
| POST auth/change-password | Igual | currentPassword, newPassword → 204 |
| POST auth/forgot-password | POST auth/temporary-password | login → 202 genérico. Express gestiona la contraseña temporal y el correo |
| GET content/pages/:page | Local | Página → textos |
| GET users/roles | GET roles | Sin cuerpo → roles y permisos |
| POST users | Igual | username, email, firstName, lastName, idType, idNumber, roles → usuario creado |
| GET quotes/markets | Igual | Sin cuerpo → mercados activos y límites |
| POST quotes/simulations | Igual | businessType, insuredValues, currency → primas simuladas |
| GET quotes | Igual | Filtros y paginación → página de cotizaciones |
| GET quotes/:id | Igual | ID → negocio, importe, prima, vigencia y revisión |
| POST quotes | Igual | businessName, businessType, businessIdType, businessIdNumber, insuredValue, currency, startDate, validityDays, reason → quoteId, aggregateVersion |
| POST quotes/:id/{approve,reject} | Igual | reason → quoteId, aggregateVersion |
| POST quotes/:id/issue | Igual | reason → policyId, aggregateVersion |
| GET policies | Igual | Filtros y paginación → página de pólizas |
| GET policies/:id | Igual | ID → resumen, versiones y última cancelación |
| GET policies/:id/movements | Igual | ID y paginación → página de movimientos |
| POST policies/:id/endorsements | Igual | effectiveDate, insuredValue, reason → versión, prima e impacto |
| POST policies/:id/cancel | Igual | effectiveDate, reason → cancelación, estado, devolución e impacto |
| POST policies/:id/cancellation/withdraw | Igual | reason → estado, reversión e impacto |
| GET operations/outbox | Igual | Sin cuerpo → estado del publicador y contadores |
| GET operations/outbox/failed | Igual | Consulta → mensajes fallidos |
| POST operations/outbox/:eventId/replay | Igual | reason → resultado del reintento |
| GET operations/projections/stalled | Igual | Consulta → agregados detenidos |
| GET operations/projections/checkpoints/:aggregateId | Igual | ID → puntos de control |
| POST operations/projections/rebuild | Igual | reason → resultado de reconstrucción |

El BFF usa internamente `POST /api/auth/refresh`. Reenvía `Idempotency-Key` al crear usuarios y al crear, decidir o emitir cotizaciones, endosar, cancelar o retirar cancelaciones. La simulación no requiere clave. Los comandos devuelven la versión confirmada y la consulta puede reflejarla más tarde.

## Errores

Problem Details incluye `type` con patrón `urn:northgate:error:<code>`, `title`, `status`, `detail`, `instance`, `code`, `correlationId` y `timestamp`. Por ejemplo, a `QUOTE_NOT_FOUND` le corresponde `urn:northgate:error:quote-not-found`. Cuando hay errores por campo, `errors` es una lista de objetos `{field, code, message}`. Puede omitirse si está vacía.

### Simulaciones de póliza

Ambos POST requieren sesión y CSRF, sin Idempotency-Key. Devuelven 200 con policyId, effectiveDate, termStart, termEnd, termDays, remainingDays y currency. Las fechas son ISO y los importes son números en la moneda de la póliza. Aplican las validaciones y errores del comando sin registrar cambios.

| Ruta | Permiso | Cuerpo | Campos adicionales |
|---|---|---|---|
| /api/policies/:id/endorsements/simulation | POLICY_ENDORSE | insuredValue, effectiveDate | currentInsuredValue, newInsuredValue, currentAnnualPremium, newAnnualPremium, financialImpact (con signo y ajustes) |
| /api/policies/:id/cancel/simulation | POLICY_CANCEL | effectiveDate | annualPremium, refund (positivo) |
