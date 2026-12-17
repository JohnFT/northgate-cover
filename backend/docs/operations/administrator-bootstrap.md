# Administrator bootstrap

The first administrator account is created automatically when the application
starts. Bootstrap is **disabled by default** and should be enabled only for
the first start of a new environment.

## Environment variables

| Variable | Property | Required when enabled |
|---|---|---|
| `ADMIN_BOOTSTRAP_ENABLED` | `northgate.identity.bootstrap.enabled` | — (default `false`) |
| `ADMIN_BOOTSTRAP_USERNAME` | `northgate.identity.bootstrap.username` | yes |
| `ADMIN_BOOTSTRAP_PASSWORD` | `northgate.identity.bootstrap.password` | yes; must satisfy the password policy (`northgate.identity.password.*`) |
| `ADMIN_BOOTSTRAP_FIRST_NAME` | `northgate.identity.bootstrap.first-name` | yes |
| `ADMIN_BOOTSTRAP_LAST_NAME` | `northgate.identity.bootstrap.last-name` | yes |
| `ADMIN_BOOTSTRAP_ID_NUMBER` | `northgate.identity.bootstrap.id-number` | yes |

If bootstrap is enabled and any of these is missing, startup fails with
`Administrator bootstrap configuration is incomplete`.

Supply the password through a secret store or an environment variable for
that start only. Do not commit it to `.env`, `application.yml` or any
repository.

## Procedure

1. Set `ADMIN_BOOTSTRAP_ENABLED=true` and the variables above.
2. Start the application. After the database migrations run, it logs one of
   the following:
   - `Initial administrator provisioned (userId=…)`: the account was created.
   - `Administrator bootstrap skipped: an active administrator exists`: nothing
     was changed.
3. Sign in with the configured username and password, and change the
   password.
4. **Disable bootstrap and remove the secrets.** Set
   `ADMIN_BOOTSTRAP_ENABLED=false` (or unset it), delete
   `ADMIN_BOOTSTRAP_PASSWORD` and the other `ADMIN_BOOTSTRAP_*` values from the
   environment or secret store, and restart. While bootstrap is enabled, the
   password stays in the process environment.

## Behaviour

| Database state | Result |
|---|---|
| No administrator account | The administrator is created. |
| An active administrator exists | Skipped; nothing changes. Restarts are safe. |
| Administrator accounts exist, none active | **Startup fails.** Reactivate an administrator; bootstrap never creates a replacement. |
| Username or identification number already used | **Startup fails.** Existing users are never modified, reactivated or given new credentials. |
| Password violates the policy | **Startup fails.** Nothing is written. |

- Several instances can start at once: they serialize on the administrator
  protection lock, and only one creates the account.
- Creation is atomic: the user, credentials, `ADMIN` role, audit records
  (actor `SYSTEM`) and the `user.user.created` Outbox message are written
  together or not at all.
- Logs and error messages never contain the configured username,
  identification number, password or password hash.
