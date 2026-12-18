# Administrator bootstrap

The first administrator account is created automatically when the application
starts. Bootstrap is **disabled by default** and should be enabled only for
the first start of a new environment.

## Environment variables

| Variable | Property | Required when enabled |
|---|---|---|
| `ADMIN_BOOTSTRAP_ENABLED` | `northgate.identity.bootstrap.enabled` | — (default `false`) |
| `ADMIN_BOOTSTRAP_USERNAME` | `northgate.identity.bootstrap.username` | yes |
| `ADMIN_BOOTSTRAP_EMAIL` | `northgate.identity.bootstrap.email` | no; lets the administrator sign in with it and receive temporary passwords |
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

## Frequently asked questions

### Is there a default `root` / `root` account?

No. The application ships with **no default user or password**. A fixed
default would be a known credential in every environment. The first account
exists only after you run the bootstrap above with your own values.

A password such as `root` is also rejected: the password policy requires
**8 to 128 characters** (`northgate.identity.password.*`). With a shorter
password, startup fails with a policy violation and nothing is written.

### Do I need the bootstrap on every start?

No, **only once per database**. The administrator is stored in PostgreSQL. In
local development, the `postgres_data` Docker volume keeps it across restarts
of the container and of the application. Run the bootstrap again only when the
database is new or empty, for example after `docker compose down -v`.

### How do I create other users (AGENT, RISK_ANALYST)?

**There is currently no API for this.** The backend has no endpoint for user
registration, user management or role assignment (see
`docs/frontend-handoff.md`, section 15). The bootstrap creates exactly one
`ADMIN` account, and the ADMIN role has every permission. Creating more users
requires new backend functionality.

### Local development example

Set these values for the first start only, then remove them (procedure step 4):

```bash
cd backend
set -a; source ../../../.env; set +a
export ADMIN_BOOTSTRAP_ENABLED=true \
       ADMIN_BOOTSTRAP_USERNAME=admin \
       ADMIN_BOOTSTRAP_PASSWORD='choose-a-local-password-of-8+-chars' \
       ADMIN_BOOTSTRAP_FIRST_NAME=Local \
       ADMIN_BOOTSTRAP_LAST_NAME=Admin \
       ADMIN_BOOTSTRAP_ID_NUMBER=00000001
./gradlew bootRun
```

Then sign in with `admin` and that password (`POST /api/auth/login`).
