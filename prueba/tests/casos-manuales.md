# Manual test cases

Run them in the isolated preview (`./preview.sh`, see
[PREVIEW.md](../../PREVIEW.md)), never against the development database.

- Application: http://127.0.0.1:4201/login
- Emails: http://127.0.0.1:8026 (Mailpit)
- User `admin` or `admin@northgate.test`. Password:
  `grep '^PREVIEW_PASSWORD=' secrets/preview/.env`

The UI starts in Spanish (default locale), so expected texts are quoted as they
appear on screen in Spanish, with the meaning in parentheses where useful. Tick
each case when tested. If one fails, write down what you saw and at which step.

## 1. Language and texts from the BFF

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 1.1 | Open `/login` in a private window | Texts in Spanish; the tab says "Iniciar sesión \| Northgate Cover" | |
| 1.2 | In the language selector (top right) choose English | Texts and tab title change, without reloading the page | |
| 1.3 | Reload the page (F5) | Still English: the server already renders it in English (`ng-locale` cookie) | |
| 1.4 | View source (Ctrl/Cmd+U) | The HTML already contains the texts and `<html lang="en">` | |
| 1.5 | Switch back to Español | Everything is Spanish again | |
| 1.6 | Right panel of the login page (wide screen) | No business figures: access control, sessions and audit | |

## 2. Sign-in

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 2.1 | Submit the empty form | "Escribe tu usuario y tu contraseña." (enter your username and password) | |
| 2.2 | User `admin` with a wrong password | Generic wrong username or password message | |
| 2.3 | Sign in with `admin@northgate.test` and the right password | Dashboard: "Hola, Northgate" | |
| 2.4 | Sign out and sign in with `admin` | Also works | |
| 2.5 | Signed out, open `/quotes` | Redirects to `/login` | |

## 3. Forgot password

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 3.1 | On the login page, "¿Olvidaste tu contraseña?" → submit empty | "Escribe tu usuario o tu correo." | |
| 3.2 | Enter `no-existe` and submit | The same "check your email" message as with a real account; Mailpit receives nothing | |
| 3.3 | Enter `admin` and submit | Same message; Mailpit receives a Spanish email with a temporary password and a link to the login | |
| 3.4 | Repeat 3.3 within a minute | Same message on screen; no second email | |
| 3.5 | Sign in with the usual password (not the temporary one) | Still works; sign out | |

## 4. Forced change after a temporary password

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 4.1 | Sign in with `admin` and the temporary password from the email | Goes to "Elige una contraseña nueva" (choose a new password) | |
| 4.2 | Try `/`, `/quotes` or `/policies` in the address bar | Always back to `/change-password` | |
| 4.3 | New password shorter than 15 characters | "La contraseña nueva debe tener al menos 15 caracteres." | |
| 4.4 | Confirmation does not match | "Las contraseñas nuevas no coinciden." | |
| 4.5 | Temporary password mistyped (valid new one) | "La contraseña actual no es correcta." | |
| 4.6 | Everything correct (write down the new password) | Back to the login with "Tu contraseña se cambió…" | |
| 4.7 | Sign in with the new password | Dashboard as usual | |
| 4.8 | Try the previous and the temporary password | Neither works | |

> From here on the admin's password is the new one, not the one in `secrets/preview/.env`.

## 5. Voluntary password change

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 5.1 | Side menu, "Cambiar contraseña" | Title "Cambia tu contraseña"; the first field is "Contraseña actual" | |
| 5.2 | "Cerrar sesión" from that screen | Back to the login | |
| 5.3 | (Optional) Change it again | Same as 4.6 and 4.7 | |

## 6. Workspace and quotes

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 6.1 | Fresh dashboard | Cards at 0, "Ahora mismo no hay nada pendiente.", empty tables with their message | |
| 6.2 | "Nueva cotización": fill business, type, value, date (today to 60 days) and reason | The label says "Valor asegurado (EUR)"; after creating you return to the dashboard with "Guardado. Actualizando…" and the quote appears | |
| 6.3 | Quotes: filter by name, type and status | The table filters; statuses and types in Spanish | |
| 6.4 | Open the quote detail | Amounts in euros in Spanish format (`250.000,00 €`), dates like `1 mar 2026` | |
| 6.5 | Switch to English on the detail | Same data in English format (`€250,000.00`, `1 Mar 2026`) | |
| 6.6 | If the quote is ready to issue, "Emitir póliza" with a reason | It appears in Policies and on the dashboard | |

## 7. Risk review (R07)

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 7.1 | Create a quote for 500,000 EUR | No review needed; it can be issued | |
| 7.2 | Create a quote for 500,001 EUR | Review pending; issuing is not offered | |
| 7.3 | Risk review page | Lists the open quotes with pending review | |
| 7.4 | Approve 7.2 with a reason | It leaves the pending list, appears in the History tab with reviewer and message, and can be issued | |
| 7.5 | Create another one over the threshold and reject it | It cannot be issued | |

## 8. Policy operations (R04, R05, R06)

Use an ACTIVE policy (start date today).

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 8.1 | Open the policy detail | Summary, versions and movements; the issue movement equals the annual premium | |
| 8.2 | Endorse: new insured value and an effective date | Before confirming, the screen shows the calculation from the backend (rate, minimum premium, loading, days left with dates, adjustment) | |
| 8.3 | Confirm the endorsement | Result screen; a new version and an ENDORSEMENT movement with the same amount as the preview | |
| 8.4 | Endorse again with a future date, then try a third endorsement | The third is rejected: only one pending endorsement at a time | |
| 8.5 | Withdraw the pending endorsement | Version marked withdrawn; an ENDORSEMENT_REVERSAL movement offsets it; a new endorsement is allowed | |
| 8.6 | Cancel with a future effective date | Preview of the refund, then a negative CANCELLATION movement | |
| 8.7 | Withdraw the cancellation | Policy is ACTIVE again; a CANCELLATION_REVERSAL movement offsets the refund | |
| 8.8 | Movements tab | Ordered by effective date, each one with its reference and expandable details; the net premium adds up | |

## 9. Create users

As `admin`, side menu "Crear usuario" (`/admin/users/new`).

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 9.1 | Open the screen | Fields: first name, last names, username, email, document type (citizen id by default), document number. Three unchecked roles; "0 de 24 permisos" | |
| 9.2 | Choose Agent, then Analyst | Only one stays checked; the ✓ permissions change ("7 de 24" agent, "5 de 24" analyst); the summary shows the chosen role | |
| 9.3 | "Crear usuario" with empty fields or no role | "Completa todos los campos y elige un rol." | |
| 9.4 | Email `sin-arroba` or username `con espacio` | "Revisa los datos: alguno no tiene el formato esperado." | |
| 9.5 | Fill everything (e.g. user `ana.perez`, email `ana@northgate.test`, foreigner id `10203040`), role Agent, "Crear usuario" | "Usuario creado": can sign in as `ana.perez` or the email with the document number for 72 h (UTC) | |
| 9.6 | "Crear otro usuario" and repeat the same username, email or document number | "Ya existe un usuario con ese usuario, correo o número de documento." | |
| 9.7 | Sign out and sign in with `ana.perez` and `10203040` | Goes to "Cambia tu contraseña" | |
| 9.8 | Change the password and sign in again | Agent dashboard: Quotes and Policies, no "Crear usuario" or "Revisión de riesgos" | |
| 9.9 | Type `/admin/users/new` by hand with that user | Sent back to the dashboard | |
| 9.10 | Create another user and, without signing in, use "forgot password" with their email | The email reaches Mailpit; the document number no longer works and the temporary password does | |

## 10. Markets (administration)

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 10.1 | As `admin`, open Markets | One card per market (EUR, USD, COP) with its versions and validity periods | |
| 10.2 | Create a new EUR version with a different review threshold and schedule it | New quotes use the new version; existing quotes keep theirs | |
| 10.3 | Sign in as an agent | No Markets entry in the menu | |

## 11. Appearance

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 11.1 | Theme button (sun/moon) | Switches between light and dark; kept after reload | |
| 11.2 | ☰ on desktop | The sidebar collapses to icons and back | |
| 11.3 | Narrow window (mobile) | Sidebar hidden; ☰ opens it as a drawer; Esc or tapping outside closes it | |
| 11.4 | "Ir a…" menu filter | Filters links by name, in the current language | |

## 12. Simple backend

| # | Steps | Expected result | ✔ |
|---|---|---|---|
| 12.1 | `node preview/sync-check.mjs` | Passes: a policy created in each backend reaches the other | |
| 12.2 | `BFF_BACKEND=simple ./preview.sh`, then repeat 6.2, 6.6 and 8.2–8.3 | Same screens and results, now served by the simple backend | |
| 12.3 | Back to `./preview.sh` (main backend) | The policy changed in 12.2 shows the same versions and movements | |
