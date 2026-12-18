# Tests

Los tests automáticos viven junto al código de cada módulo, donde Gradle y Angular los buscan por convención. Moverlos aquí obligaría a reconfigurar ambos builds sin ganar nada. Esta carpeta los indexa y reúne las pruebas manuales.

| Suite | Ubicación | Qué cubre | Cómo ejecutar (desde la raíz) |
| --- | --- | --- | --- |
| Backend (JUnit, Testcontainers) | [`src/backend/src/test/java`](../src/backend/src/test/java/com/northgate/insurance/) | Dominio (tarificación, prorrateo, cotización, póliza), API HTTP, idempotencia, proyecciones, arquitectura y flujos completos (`e2e/`) | `(cd prueba/src/backend && ./gradlew test)` |
| BFF (Vitest) | `src/frontend/src/api/**/tests` | Validación, formato de errores, sesión, CSRF y proxy de cotizaciones y pólizas | `(cd prueba/src/frontend && npm run test:bff)` |
| Angular (Vitest) | `src/frontend/src/app/**/*.spec.ts` | Componentes y servicios de la SPA | `(cd prueba/src/frontend && npm test)` |
| Humo de la vista previa | [`preview-check.mjs`](../../preview-check.mjs) | Acceso, consultas, SSR y cierre de sesión contra la vista previa en marcha | `node preview-check.mjs` |
| Manuales | [casos-manuales.md](casos-manuales.md) | Recorridos en el navegador con resultado esperado | Con `./preview.sh` |

Los tests del backend y del BFF que usan Testcontainers necesitan Docker; la configuración de Colima está en el [README principal](../../README.md#tests). La correspondencia entre criterios de aceptación y tests está en [criterios-aceptacion.md](../especificacion/criterios-aceptacion.md).
