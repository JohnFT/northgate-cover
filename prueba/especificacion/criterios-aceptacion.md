# Criterios de aceptación

Se usa la [numeración de alcance](alcance.md). Salvo indicación contraria, el mercado es EUR v1. Cada fila se lee como «Dado / Cuando / Entonces». Los enlaces identifican pruebas existentes, sin presuponer su ejecución.

| ID | Dado | Cuando | Entonces | Evidencia |
|---|---|---|---|---|
| R01.1 | Restaurante asegurado por 100.000 EUR | Se cotiza | La prima anual es 340,00 EUR | [Ciclo][c] |
| R01.2 | Oficina asegurada por 10.000 EUR | Se calcula la prima | Se aplica el mínimo de 150,00 EUR | [Tarifa][t] |
| R01.3 | Oficina asegurada por 125.012,50 EUR | Se redondea 150,015 con HALF_UP | Se obtienen 150,02 EUR | [Tarifa][t] |
| R02.1 | Varias cotizaciones proyectadas | Se recorren las páginas tras reconstruir las vistas | Se conservan el orden y el total exacto | [Consultas][q] |
| R02.2 | Una póliza existente | Se pide el detalle por ID y sus movimientos | El BFF devuelve las versiones y los movimientos correspondientes | [Pólizas BFF][p] |
| R03.1 | Una cotización vigente habilitada | Se emite y se intenta otra emisión con clave nueva | La primera crea la póliza y la segunda devuelve 409 POLICY_ALREADY_EXISTS | [Ciclo][c] |
| R03.2 | Una cotización abierta | El reloj alcanza expiredAt | La consulta devuelve EXPIRED | [Proyección][v] |
| R03.3 | Una cotización vencida | Se intenta emitir | Se rechaza con QUOTE_EXPIRED | [Cotización][qa] |
| R03.4 | Inicio el 01/03/2023 | Se calcula el término anual | Termina el 29/02/2024 inclusive y suma 366 días | [Prorrateo][pr] |
| R04.1 | Póliza activa de restaurante por 100.000 EUR | Se endosa a 150.000 EUR | Se devuelve 201, el impacto es positivo y se ven dos versiones | [Ciclo][c], [Pólizas BFF][p] |
| R04.2 | Prima que sube de 340 a 510 EUR y quedan 183 de 366 días | Se aplica el endoso | El ajuste es +85,00 EUR | [Prorrateo][pr] |
| R04.3 | Póliza con un endoso programado (aún no vigente) | Se intenta otro endoso o su simulación, con cualquier fecha | Se devuelve 409 ENDORSEMENT_ALREADY_SCHEDULED | [Póliza][d], [Simulación][ps] |
| R04.4 | Póliza con un endoso programado | Se anula antes de su fecha efectiva | La versión queda anulada y no entra en vigor, un movimiento ENDORSEMENT_REVERSAL compensa el ajuste y se admite un endoso nuevo | [Ciclo][c], [Póliza][d] |
| R05.1 | Prima anual de 340 EUR y término del 01/03/2023 al 29/02/2024 | Se cancela con efecto el 01/09/2023 | Quedan 182 días y el impacto es −169,07 EUR | [Prorrateo][pr] |
| R05.2 | Póliza activa | Se programa una cancelación y se retira antes de su efecto | El impacto inicial es negativo y la póliza vuelve a ACTIVE | [Ciclo][c], [Pólizas BFF][p] |
| R04.S | Póliza activa | POST /api/policies/{id}/endorsements/simulation | Anticipa el impacto sin cambiar la póliza ni el libro | [Simulación][ps] |
| R05.S | Póliza activa | POST /api/policies/{id}/cancel/simulation | Anticipa el reembolso sin cambiar la póliza ni el libro | [Simulación][ps] |
| R05.3 | Cancelación programada | Se intenta retirar en la fecha efectiva | El dominio rechaza el retiro | [Póliza][d] |
| R06.1 | Emisión por 340 EUR seguida de endoso, cancelación y retiro | Se consulta el historial | Hay cuatro movimientos y la prima neta equivale a 340 EUR más el ajuste del endoso | [Ciclo][c] |
| R07.1 | Umbral de 500.000 EUR | Se cotizan 500.000 y 500.001 EUR | La primera queda NOT_REQUIRED y la segunda PENDING | [Cotización][qa] |
| R07.2 | Una nueva versión eleva el umbral a 550.000 EUR | Se cotizan 500.001 EUR antes y después del cambio | La anterior conserva PENDING y la nueva queda NOT_REQUIRED | [Cotización][qa] |
| R07.3 | Oficina por 600.000 EUR | Se intenta emitir antes y después de aprobar | Primero se obtiene 409 QUOTE_REVIEW_REQUIRED y después 201 con prima de 792,00 EUR | [Ciclo][c] |
| R07.4 | Cotización rechazada | Se intenta emitir | No se crea póliza | [Cotización][qa] |
| NFR1.1 | Evento con identificador de correlación | El consumidor registra el procesamiento | El registro conserva el mismo correlationId | [Eventos][e] |
| NFR1.2 | Dos solicitudes concurrentes con la misma clave y contenido | Se crea la cotización | Se registra una sola cotización y se reproduce la respuesta | [Concurrencia][i], [Cotizaciones BFF][b] |
| NFR2.1 | Página negativa o ID de cotización inexistente | Se consulta la API | Devuelve 400 VALIDATION_ERROR o 404 QUOTE_NOT_FOUND con correlationId | [Consultas][q] |
| NFR2.2 | Campos inválidos en el cuerpo | El BFF valida la cotización | Problem Details identifica los campos en errors[] | [Cotizaciones BFF][b] |

[c]: ../src/backend/src/test/java/com/northgate/insurance/e2e/PolicyLifecycleEndToEndTest.java
[t]: ../src/backend/src/test/java/com/northgate/insurance/rating/internal/domain/service/RatingServiceTest.java
[q]: ../src/backend/src/test/java/com/northgate/insurance/api/QueryAndOperationsApiTest.java
[v]: ../src/backend/src/test/java/com/northgate/insurance/projection/application/QuoteProjectionProcessorTest.java
[d]: ../src/backend/src/test/java/com/northgate/insurance/policy/internal/domain/aggregates/PolicyTest.java
[e]: ../src/backend/src/test/java/com/northgate/insurance/projection/persistence/ProcessedEventRepositoryAdapterTest.java
[i]: ../src/backend/src/test/java/com/northgate/insurance/api/IdempotentCommandConcurrencyTest.java
[p]: ../src/frontend/src/api/bff/policies/tests/policies.test.ts
[b]: ../src/frontend/src/api/bff/quotes/tests/quotes.test.ts

[qa]: ../src/backend/src/test/java/com/northgate/insurance/quotation/internal/domain/aggregates/QuoteAcceptanceTest.java
[pr]: ../src/backend/src/test/java/com/northgate/insurance/policy/internal/domain/services/ProrationTest.java
[ps]: ../src/backend/src/test/java/com/northgate/insurance/e2e/PolicySimulationTest.java
