# Casos de prueba manuales

Se prueban en la vista previa aislada (`./preview.sh`, ver [PREVIEW.md](PREVIEW.md)), nunca contra la base de desarrollo.

- Aplicación: http://127.0.0.1:4201/login
- Correos: http://127.0.0.1:8026 (Mailpit)
- Usuario `admin` o `admin@northgate.test`. Contraseña: `grep '^PREVIEW_PASSWORD=' secrets/preview/.env`

Marca cada caso al probarlo. Si falla, anota qué viste y en qué paso.

## 1. Idioma y textos desde el BFF

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 1.1 | Abre `/login` en una ventana privada | Textos en español; la pestaña dice "Iniciar sesión \| Northgate Cover" | |
| 1.2 | En el selector de idioma (arriba a la derecha) elige English | Cambian los textos y el título de la pestaña, sin recargar la página | |
| 1.3 | Recarga la página (F5) | Sigue en inglés: el servidor ya la pinta en inglés (cookie `ng-locale`) | |
| 1.4 | Ver código fuente (Ctrl/Cmd+U) | El HTML ya trae los textos y `<html lang="en">` | |
| 1.5 | Vuelve a Español | Todo vuelve a español | |
| 1.6 | Panel derecho del login (pantalla ancha) | Sin cifras de negocio: control de acceso, sesiones y auditoría | |

## 2. Inicio de sesión

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 2.1 | Envía el formulario vacío | "Escribe tu usuario y tu contraseña." | |
| 2.2 | Usuario `admin` con una contraseña incorrecta | Mensaje genérico de usuario o contraseña incorrectos | |
| 2.3 | Entra con `admin@northgate.test` y la contraseña correcta | Entra al panel: "Hola, Northgate" | |
| 2.4 | Cierra sesión y entra con `admin` | También entra | |
| 2.5 | Con la sesión cerrada, abre `/quotes` | Te lleva a `/login` | |

## 3. Olvidé mi contraseña

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 3.1 | En el login, "¿Olvidaste tu contraseña?" → envía vacío | "Escribe tu usuario o tu correo." | |
| 3.2 | Escribe `no-existe` y envía | El mismo mensaje de "revisa tu correo" que con una cuenta real; Mailpit no recibe nada | |
| 3.3 | Escribe `admin` y envía | Mismo mensaje; en Mailpit llega un correo en español con una contraseña temporal y un enlace al login | |
| 3.4 | Repite 3.3 antes de que pase un minuto | Mismo mensaje en pantalla; no llega un segundo correo | |
| 3.5 | Entra con la contraseña de siempre (sin usar la temporal) | Sigue funcionando; cierra sesión | |

## 4. Cambio obligatorio tras la contraseña temporal

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 4.1 | Entra con `admin` y la contraseña temporal del correo | Te lleva a "Elige una contraseña nueva" | |
| 4.2 | Intenta ir a `/`, `/quotes` o `/policies` en la barra de direcciones | Siempre vuelves a `/change-password` | |
| 4.3 | Contraseña nueva de menos de 15 caracteres | "La contraseña nueva debe tener al menos 15 caracteres." | |
| 4.4 | Confirmación distinta | "Las contraseñas nuevas no coinciden." | |
| 4.5 | Contraseña temporal mal escrita (nueva válida) | "La contraseña actual no es correcta." | |
| 4.6 | Todo correcto (anota la contraseña nueva) | Vuelves al login con "Tu contraseña se cambió…" | |
| 4.7 | Entra con la contraseña nueva | Entras al panel con normalidad | |
| 4.8 | Prueba la contraseña anterior y la temporal | Ninguna funciona | |

> Desde aquí la contraseña del admin es la nueva, no la de `secrets/preview/.env`.

## 5. Cambio voluntario de contraseña

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 5.1 | En el menú lateral, "Cambiar contraseña" | Título "Cambia tu contraseña"; el primer campo es "Contraseña actual" | |
| 5.2 | "Cerrar sesión" desde esa pantalla | Vuelves al login | |
| 5.3 | (Opcional) Cámbiala otra vez | Igual que 4.6 y 4.7 | |

## 6. Espacio de trabajo

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 6.1 | Panel recién instalado | Tarjetas en 0, "Ahora mismo no hay nada pendiente.", tablas vacías con su mensaje | |
| 6.2 | "Nueva cotización": rellena negocio, tipo, valor, fecha (hoy a 60 días) y motivo | La etiqueta dice "Valor asegurado (EUR)"; al crear vuelves al panel con "Guardado. Actualizando…" y la cotización aparece | |
| 6.3 | Cotizaciones: filtra por nombre, tipo y estado | La tabla filtra; estados y tipos en español | |
| 6.4 | Abre el detalle de la cotización | Valores en euros con formato español (`250.000,00 €`), fechas tipo `1 mar 2026` | |
| 6.5 | Cambia a English en el detalle | Mismos datos con formato inglés (`€250,000.00`, `1 Mar 2026`) | |
| 6.6 | Si la cotización está lista para emitir, "Emitir póliza" con un motivo | Aparece en Pólizas y en el panel | |
| 6.7 | Revisión de riesgos | Lista cotizaciones abiertas con revisión pendiente (o vacía) | |
| 6.8 | Crear usuario | Vista previa: cambiar de rol cambia los permisos marcados; "Restaurar los permisos del rol" aparece al personalizar | |

## 7. Apariencia

| # | Pasos | Resultado esperado | ✔ |
|---|---|---|---|
| 7.1 | Botón de tema (sol/luna) | Cambia entre claro y oscuro; al recargar se mantiene | |
| 7.2 | ☰ en escritorio | La barra lateral se queda solo con iconos y vuelve | |
| 7.3 | Ventana estrecha (móvil) | Barra lateral oculta; ☰ la abre como cajón; Esc o tocar fuera la cierra | |
| 7.4 | Filtro "Ir a…" del menú | Filtra los enlaces por nombre, en el idioma actual | |

## Fuera de alcance por ahora

- Probar con un usuario con menos permisos: no hay API de usuarios para crearlo.
- Aprobar o rechazar cotizaciones desde la interfaz: la pantalla aún no existe.
