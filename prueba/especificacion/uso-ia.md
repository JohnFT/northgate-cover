# Uso de IA

Se utilizaron Claude Code (Anthropic, Claude Opus 5.5) y OpenAI Codex CLI. La [declaración del backend](../src/backend/docs/ai-usage.md) delimita las fases que cubre. El historial por sí solo no identifica qué líneas escribió cada herramienta.

## Responsabilidades

El desarrollador eligió el monolito modular, DDD, arquitectura hexagonal, CQRS, PostgreSQL, outbox y RabbitMQ. Definió alcance, restricciones de seguridad y escenarios de prueba. Tras la revisión, exigió conservar la auditoría, mantener la identidad de eventos al reintentarlos y precisar el filtro de pólizas activas.

Claude Code ayudó a implementar el contrato de eventos, publicación y consumo, consultas, operaciones, OpenAPI, pruebas y documentación del backend. Codex CLI preparó esta especificación y el README raíz a partir del código, pruebas, ADR e historial.

## Verificación y correcciones

La sesión documentada del backend registró 252 pruebas aprobadas sin omisiones, compilación, empaquetado y exportación reproducible de OpenAPI. Son resultados de aquella sesión. Para esta entrega documental se revisaron rutas, aserciones, cambios y enlaces sin ejecutar las suites. La revisión de diferencias permite contrastar las propuestas con las reglas y detectar cambios ajenos al alcance.

La primera prueba aislada detectó que la configuración de Hikari generada por IA usaba duraciones incompatibles. Se sustituyeron por milisegundos. También se corrigió la guía de integración tras comprobar que el acceso con cuenta bloqueada devuelve 401 genérico. La prueba de recuperación de mensajes pasó a ejecutar el procedimiento documentado con los complementos de RabbitMQ necesarios.

El historial registra además estas correcciones. Los mensajes de commit no permiten atribuir su origen a una IA concreta.

| Commit | Corrección |
|---|---|
| `2f2c9cf` | Limitar la validación del identificador empresarial a su longitud y compactar el selector de tipo. |
| `79bead2` | Admitir localhost además de 127.0.0.1 en la vista previa. |
| `48c8bf3` | Ajustar el envío del formulario de recuperación al formato del BFF. |
| `a8e5d1b` | Uniformar el tiempo de respuesta de recuperación de contraseña. |
| `eb82c54` | Marcar como obligatorios campos de respuesta alcanzados mediante referencias anulables. |
