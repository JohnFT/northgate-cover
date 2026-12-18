# Alcance

El ejercicio plantea un agente único, importes en EUR y unas cuatro horas orientativas. El [informe técnico](../src/backend/docs/final-report.md) contiene una correspondencia provisional. Ante la ausencia del enunciado completo en el repositorio, se conserva su orden para R01 y R03–R06, se agrupan las consultas en R02 y se asigna la revisión a R07 según la consigna.

| Requisito | Resultado |
|---|---|
| R01 | Cotizar por actividad y valor asegurado con prima mínima, recargo y vigencia. |
| R02 | Buscar y consultar cotizaciones y pólizas con filtros y paginación. |
| R03 | Emitir una sola póliza anual por cotización vigente y habilitada. |
| R04 | Cambiar el valor asegurado mediante un endoso con nueva versión y ajuste proporcional. |
| R05 | Cancelar con devolución proporcional y retirar una cancelación futura con reversión. |
| R06 | Consultar movimientos de prima y saldo neto sin borrar el historial. |
| R07 | Exigir revisión si el valor supera el umbral del mercado y permitir aprobar o rechazar. |

NFR1 exige trazabilidad de operaciones y NFR2 errores consistentes. Quedan fuera del alcance base la gestión de identidad, la separación de funciones, otras monedas y la infraestructura distribuida. El registro de primas no implica cobros ni transferencias bancarias.

## Extensiones implementadas

| Extensión | Justificación |
|---|---|
| USD y COP, con EUR por defecto | Permiten aplicar tarifas y límites propios de cada mercado. |
| Autenticación y roles | Separan la emisión, la revisión de riesgo y la administración. |
| Modelo de lectura CQRS | Permite optimizar búsquedas y reconstruir vistas desde eventos. |
| Outbox transaccional y RabbitMQ | Permiten reintentar la entrega después de confirmar el cambio de negocio. |
| Redis | Comparte las sesiones del BFF entre instancias. |
| BFF Express con SSR | Centraliza el acceso al backend y precarga vistas autorizadas sin exponer tokens. |
