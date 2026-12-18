# ADR 0001 — Identity session security (Phase 6.19.8)

- **Status:** Accepted
- **Date:** 2026-12-17 (updated for Phase 6.19.8.11, security hardening)
- **Module:** Identity (`com.northgate.insurance.identity`)

## Context

Phase 6.19.8 adds the application services behind authenticated sessions:
session creation after password authentication, session validation for the
future JWT authentication converter, and session revocation. Sessions are
long-lived (refresh token TTL 7 days, absolute TTL 30 days), so every security
state change — password change, credential lock, deactivation — must
invalidate them permanently, across concurrent requests and across backend
instances.

The existing schema (V16–V18) stores current refresh token hashes in
`authentication_sessions` and consumed hashes in `refresh_token_history`, each
with its own unique constraint, and makes revoked sessions immutable through a
trigger.

## Decisions

### 1. Per-user security lock

Security operations on one user are serialized by a PostgreSQL
transaction-scoped advisory lock:

```sql
SELECT pg_advisory_xact_lock(<namespace 0x55534543>, <UUID.hashCode() of the user id>)
```

- Port: `UserSecurityLockInterface`; adapter: `UserSecurityLockAdapter`
  (JDBC, `Propagation.MANDATORY`, refuses to run without an actual
  transaction).
- Coordinates all backend instances sharing the database; no JVM
  synchronization. It needs no existing row, so it also covers users without
  credentials. It is re-entrant within a transaction and released at commit or
  rollback. PostgreSQL deadlock detection applies.
- Different users may share a key (32-bit hash). That only serializes them; it
  never weakens exclusion.
- It lives in Identity, so the User module does not depend on it, and no
  cycle is introduced (Identity → `user::api` only).

**Protocol** (every participating operation):

1. Run in a READ_COMMITTED transaction.
2. Acquire the user security lock **before** loading the user, credentials or
   sessions. Entities cached in the persistence context before the lock could
   be stale; READ_COMMITTED makes every statement after the lock observe what
   the previous holder committed. Under REPEATABLE_READ the snapshot would be
   taken by the lock statement itself, before waiting.
3. Lock order: user security lock → credentials → session rows (mass
   revocation locks them ordered by id).
4. Read the operation timestamp only after the locks are held.
5. Revalidate the authoritative user and credential state.

**Participating operations:** authentication with session creation, password
change, credential locking (failed attempts), credential unlock, role
assignment, role revocation, user deactivation, user activation,
administrator bootstrap, logout,
administrative revocation, refresh token reuse revocation.

**Global lock order:**

1. Administrator protection lock: the singleton row in
   `administrator_protection`, taken only by deactivation and by revocation
   of the `ADMIN` role.
2. User security lock.
3. Credentials, then session rows ordered by id.

Login never takes the administrator lock, and no operation takes it after a
user security lock, so the order cannot invert. Authorization checks run
after the locks so that they read current state, even when actor and target
are the same user.

**Not yet participating:** credential creation (it cannot conflict with an
existing session) and the future refresh token rotation handler.

**Bounded wait** (`northgate.identity.locking.user-lock-timeout`, default
`5s`, allowed range 100 ms to 60 s):

- The adapter sets `lock_timeout` transaction-locally for the lock statement
  only, then restores the previous value.
- A timeout (55P03) or deadlock (40P01) aborts the PostgreSQL transaction. It
  surfaces as `SecurityLockUnavailableException` (`SERVICE_UNAVAILABLE`, a
  sanitized 503), and the whole operation rolls back.
- There is no server-side retry: an aborted transaction cannot continue.
  Clients may retry with backoff.
- On login only, a lock timeout is reported as the ordinary authentication
  failure, because unknown usernames never take the lock. Every other
  exception propagates.
- The administrator protection row lock is still unbounded.

### 2. Authentication and session creation in one transaction

`AuthenticationCommandHandler`:

1. Resolves the username to a user id **outside** any transaction (ids and
   usernames are immutable). Unknown usernames are rejected here after a dummy
   hash verification.
2. Runs a single READ_COMMITTED transaction (`TransactionTemplate`): lock →
   reload user and credentials → timestamp → lock-state check → password
   verification → failed-attempt bookkeeping, or success reset plus session
   creation.

It refuses to run inside an existing transaction, because the earlier lookup
would then share the persistence context and could serve stale entities.

`SessionCreationService.create` is package-private and is called only by the
handler after the password has been verified. No operation creates a session
from a bare user id. Inside the caller's transaction it:

1. Acquires the lock again (re-entrant).
2. Re-asserts that the user is active and the credentials are unlocked.
3. Reserves a unique refresh token hash.
4. Creates the session with `AuthenticationSession.create`.
5. Persists the session and the `SessionCreated` audit record.
6. Signs the HS256 access token last, capped at the effective session
   expiration (`min(absolute, refresh token expiration)`).

A signing failure rolls everything back.

Failures are returned as `Optional.empty()`, never thrown, so the
failed-attempt counter, lockout and revocations commit.

### 2a. User deactivation and activation

Deactivation and activation are Identity operations
(`DeactivateUserCommandHandler`, `ActivateUserCommandHandler`). They call the
User module through `user::security` (`UserStatusManagementInterface`), a
named interface that only Identity declares as a dependency. It lives in
`com.northgate.insurance.user.security` and not under `user.api`, because
`@NamedInterface` propagates to subpackages by default.

Two ArchUnit rules enforce the restriction
(`UserStatusOrchestrationArchitectureTest`):

- Only the two handlers, Identity wiring and the User module may depend on
  `user.security`.
- Only `UserStatusManagementService` may call `User.deactivate` or
  `User.activate`.

**Deactivation** runs in one READ_COMMITTED transaction:

1. Acquire the administrator protection lock, then the user security lock.
2. Require `USER_DEACTIVATE`.
3. Load the target.
4. If the target is an active administrator, require another active
   administrator (`LAST_ADMINISTRATOR_PROTECTED`).
5. Apply the status change, which writes the `USER` audit record and the
   `user.user.deactivated` Outbox message.
6. Revoke every active session (`USER_DEACTIVATED`).

A concurrent login either commits first (its session is revoked in step 6) or
waits for the lock and then reads the user as inactive.

**Activation:**

1. Acquire the user security lock.
2. Require `USER_ACTIVATE`.
3. Revoke any session that is still active, as defense in depth; only a
   session from before the deactivation could exist.
4. Activate, which writes the audit record and the `user.user.activated`
   Outbox message.

Revoked sessions are immutable, so reactivation never restores a session, and
a new login is required.

### 2b. Administrator bootstrap (Phase 6.19.16)

The initial administrator is provisioned at startup by
`BootstrapAdministratorCommandHandler`, triggered by
`AdministratorBootstrapRunner` when `northgate.identity.bootstrap.enabled` is
true. It is disabled by default. The operational steps are in
`docs/operations/administrator-bootstrap.md`.

**One READ_COMMITTED transaction:**

1. Take the administrator protection lock. Concurrent instances serialize
   here, and every read below sees committed state.
2. If an active administrator exists, change nothing.
3. If administrator accounts exist but none is active, fail startup. An
   inactive administrator is never replaced or reactivated automatically.
4. Validate the password with `PasswordPolicy`.
5. Create the user through `user::security` (`UserProvisioningInterface`). A
   username or identification number collision fails startup; existing users
   are never modified.
6. Take the new user's security lock, then create credentials with the
   `ADMIN` role only, hashed with the configured Argon2 encoder.

User, credentials, role, audit records and the `user.user.created` Outbox
message commit together or not at all. The lock order is administrator
protection, then user, the same as deactivation and `ADMIN` revocation.

**System attribution.** No actor exists yet, so no `UserId` or authentication
context is invented:

- `User.createBySystem` and `UserCredentials.createBySystem` produce creation
  events with no performer.
- The audit mappers record those events as `SYSTEM`.
- The existing `create` factories still require a performer.
- ArchUnit rules allow `User.createBySystem` only from
  `UserProvisioningService`, `UserCredentials.createBySystem` only from the
  bootstrap handler, and `user.security` only from the Identity orchestration
  packages.

**Failure reporting.** Failures raise `AdministratorBootstrapException`, which
is never an HTTP response. Its messages name the condition but not the
configured values. The duplicate-user cause is dropped, because database
constraint messages contain the conflicting values.

### 3. Global refresh token hash uniqueness

New table `write_model.refresh_token_hashes` (V19), a write-once registry of
every hash ever issued:

- The primary key is the authoritative uniqueness check across current and
  consumed tokens.
- Reservations use `INSERT … ON CONFLICT DO NOTHING`. A collision returns 0
  rows instead of raising, which would abort the PostgreSQL transaction. A
  concurrent insert of the same hash waits on the key and then reports the
  collision.
- Foreign keys from `authentication_sessions.refresh_token_hash` and
  `refresh_token_history.token_hash` guarantee that no hash exists without a
  reservation.
- Triggers forbid `UPDATE`, `DELETE` and `TRUNCATE`, so a hash, including a
  consumed one, can never be issued again.
- Existing hashes are backfilled by the migration.

`RefreshTokenGenerationService` generates tokens from `SecureRandom` (32
bytes, 256 bits, configured by `refresh-token-size`) and makes at most 5
attempts. It runs non-authoritative pre-checks against both token tables and
then reserves the hash. Only SHA-256 hashes are persisted. Exhaustion raises
`REFRESH_TOKEN_GENERATION_FAILED` (500).

**Freshness (V20).** A consumed hash satisfies V19's foreign key, and the
sessions unique constraint only covers current hashes, so V19 alone would
not stop a consumed hash from becoming current again. A `BEFORE INSERT OR
UPDATE OF refresh_token_hash` trigger on `authentication_sessions` therefore
requires the registry row's `xmin` to equal the current transaction id: a
hash can become current only in the transaction that reserved it.

Database-level limitations:

- Reservations must not be made inside a savepoint (subtransaction).
- After 32-bit transaction ID wraparound, an ancient reservation could in
  theory match again.
- The trigger does not check that a history row's hash was the session's
  previous current hash. The rotation handler must do that.

**Trade-offs:**

- One extra insert per issued token.
- The registry grows without bound: there is no retention policy yet, and
  pruning it would weaken the reuse guarantee.
- The registry is the only correct place for the uniqueness check. Trigger
  checks across the two tables race under READ_COMMITTED; a single combined
  table would have required restructuring V16–V17.

### 4. Session revocation

`SessionRevocationReason` is a typed enum persisted by name and restricted by
a CHECK constraint (V19). Its values are `USER_LOGOUT`, `PASSWORD_CHANGED`,
`USER_DEACTIVATED`, `CREDENTIALS_LOCKED`, `REFRESH_TOKEN_REUSE` and
`ADMINISTRATIVE_REVOCATION`.

`SessionRevocationService`:

| Operation | Authorization | Reason | Actor |
|---|---|---|---|
| `logout` | Caller must own the session (otherwise `SESSION_NOT_FOUND`) | USER_LOGOUT | owner |
| `revokeSession` | `Permission.SESSION_REVOKE` (ADMIN) | ADMINISTRATIVE_REVOCATION | admin |
| `revokeAllSessions` | `Permission.SESSION_REVOKE` (ADMIN) | ADMINISTRATIVE_REVOCATION | admin |
| `revokeAllForSecurityEvent` | Caller's use case (`MANDATORY`) | PASSWORD_CHANGED, USER_DEACTIVATED, CREDENTIALS_LOCKED, ADMINISTRATIVE_REVOCATION | user or SYSTEM |
| `revokeForRefreshTokenReuse` | Internal | REFRESH_TOKEN_REUSE | SYSTEM |

- The session owner is resolved with a scalar query, so no entity is cached
  before the row lock. Then: user lock → `SELECT … FOR UPDATE` on the session
  → timestamp → domain revoke → save → audit, all in one transaction.
- Revocation is permanent: the domain refuses it, and the V18 trigger rejects
  any update of a revoked row. It is idempotent: a revoked or expired session
  is skipped, and no event is produced.
- Integration with existing operations:
  - Password change revokes every session, including the caller's
    (PASSWORD_CHANGED, actor = user).
  - A failed attempt that locks the credentials revokes every session
    (CREDENTIALS_LOCKED, SYSTEM) in the same committed transaction.
  - Unlock revokes any session that survived, as defense in depth, before
    lifting the lock, so access tokens issued before the lock never become
    valid again.
- **Refresh token reuse:** the revocation must commit before the failure is
  reported. `revokeForRefreshTokenReuse` is its own top-level READ_COMMITTED
  transaction. The future rotation handler must return a reuse outcome from
  its transaction (or call this method as a separate top-level transaction)
  and raise `REFRESH_TOKEN_REUSE_DETECTED` only after commit. It must not
  throw inside the transaction that performs the revocation. Do not call it
  with `REQUIRES_NEW` while holding the session row lock, because that
  deadlocks.

### 5. Session validation

`SessionValidationService.validate(sessionId, subject)` runs in a read-only
READ_COMMITTED transaction against the write model. It checks:

1. The session exists and belongs to the JWT subject; otherwise
   `SESSION_NOT_FOUND`.
2. The session is not revoked (`SESSION_REVOKED`) and not expired
   (`SESSION_EXPIRED`). Expiration applies from the exact instant.
3. The user is active, and the credentials exist and are unlocked; otherwise
   `SESSION_NOT_ACTIVE`.
4. As a second line of defense, the password has not changed since the
   session was created.

The session is never modified or renewed. The result (`ValidatedSession`)
carries no roles, permissions or token material; authorization stays
server-side through `AuthorizationServiceInterface`.

### 5a. JWT authentication converter

`NorthgateJwtAuthenticationConverter` parses `sub` (with `UserId.of(String)`)
and `sid`, then calls `SessionValidationService.validate`. The principal is
the returned `ValidatedSession.userId()`, and authorities are resolved
server-side from `AuthorizationServiceInterface`.

- Only the codes validation produces (`SESSION_*`, `AUTHENTICATION_FAILED`)
  and malformed claims become `invalid_token` (401).
- Any other failure becomes an `AuthenticationServiceException`.
- The bearer filter's failure handler is configured not to rethrow it, so the
  entry point resolves its cause through the global handler as a sanitized
  500 (or 503) rather than reporting invalid credentials.

### 6. Error codes and public normalization

| Code | HTTP | Public response |
|---|---|---|
| SESSION_NOT_FOUND, SESSION_EXPIRED, SESSION_REVOKED, SESSION_NOT_ACTIVE, INVALID_REFRESH_TOKEN, REFRESH_TOKEN_REUSE_DETECTED | 401 | `AUTHENTICATION_FAILED`, "Authentication failed." |
| REFRESH_TOKEN_GENERATION_FAILED, ACCESS_TOKEN_GENERATION_FAILED | 500 | `INTERNAL_SERVER_ERROR`, "An unexpected error occurred." |

- `GlobalExceptionHandler` normalizes every 401 business exception and logs
  the specific code with the correlation id. No metadata is exposed, and the
  RFC 9457 structure is unchanged.
- `AUTHENTICATION_FAILED` messages must stay generic by contract.
- `HttpErrorMapper` stays exhaustive.
- `AuthenticationSession` now raises `SESSION_REVOKED`, `SESSION_EXPIRED` and
  `INVALID_REFRESH_TOKEN`. Internal invariants stay
  `IllegalArgumentException`.

### 7. Session audit events

`IdentityAuditEventMapper` maps session events with aggregate type
`AUTHENTICATION_SESSION` and the session id as aggregate id. It preserves the
event id, aggregate version and `occurredAt`.

- **SessionCreated:** actor `USER:<id>`; metadata `userId`,
  `refreshTokenExpiresAt`, `sessionExpiresAt`.
- **RefreshTokenRotated:** actor `USER:<id>`; metadata `userId`,
  `previousRefreshTokenExpiresAt`, `refreshTokenExpiresAt`,
  `sessionExpiresAt`.
- **SessionRevoked:** actor `USER:<id>`, or `SYSTEM` when automated; reason
  and metadata `revocationReason`; metadata `userId`.

Tokens, hashes, passwords, cookies and keys are never mapped.
`IdentityIntegrationEventMapper` returns `Optional.empty()` for all three:
audited transactionally, not published.

### 8. Timestamps

Security timestamps are taken from the injected `Clock` after the locks are
held, and truncated to microseconds (`SecurityTimestamps`). This matches
PostgreSQL `TIMESTAMPTZ` precision, so reloaded sessions compare exactly.
Access token `iat` and `exp` are whole seconds, and `exp` is rounded down.

## Security limitations

- **Role changes do not revoke sessions.** This is by design: permissions are
  resolved server-side on every request. It relies on the future JWT
  converter never trusting role claims.
- **Clock skew.** Domain checks reject operation times earlier than a
  session's last modification. Instances need synchronized clocks (NTP);
  validation treats a session from the "future" as not active.
- **Timing differences** in authentication remain and are documented on
  `AuthenticationCommandHandler`. Unknown usernames take no lock and open no
  transaction.
- **Lock contention.** A burst of logins for one username can queue on the
  user lock and time out. Those attempts are reported as failed logins, so
  rate limiting is needed to keep the user able to sign in. The
  administrator protection lock has no timeout.
- **Direct database writes** bypass every application protocol. Only the
  V18–V20 triggers and constraints still apply.
- **No rate limiting yet.** It is required in the HTTP layer, per source and
  per username.
- **Registry growth.** The hash registry has no retention policy.
- **Bootstrap secret in memory.** While bootstrap is enabled, the configured
  password stays in the environment and in the bound properties for the
  lifetime of the process. Disable bootstrap and remove the secrets after the
  first start.

## Pending work (Phase 6.19.9 and later)

- **JWT decoder and validators:** verify issuer, audience, `typ=at+jwt`,
  HS256, `exp` and `nbf` with the configured clock skew, `sid` and `sub`.
- **JWT authentication converter:** call `SessionValidationService` on every
  request and resolve permissions server-side.
- **Resource server integration.**
- **Refresh rotation command handler** (READ_COMMITTED):
  1. Look up the hash in the sessions table.
  2. If it is not current, look it up in the history; a match is reuse →
     `revokeForRefreshTokenReuse` committed, then `REFRESH_TOKEN_REUSE_DETECTED`.
  3. Otherwise: user lock → session `FOR UPDATE` → timestamp → revalidate user
     and credentials → reserve the new hash → `rotateRefreshToken` → append
     the history row → audit.
- **User management endpoints:** expose deactivation and activation only
  through the Identity handlers.
- **Login, refresh and logout HTTP endpoints:** refresh cookie, CSRF and rate
  limiting; map an empty authentication result and any 409 to
  `AUTHENTICATION_FAILED`.
- **Retention policy** for revoked or expired sessions and the hash registry.

## Security scenarios requiring future automated verification

1. **Login.** It creates exactly one session, one hash reservation and one
   `SessionCreated` audit row atomically; a signing failure leaves none.
2. **Failed logins.** Unknown, inactive, credential-less, locked and
   wrong-password logins all return empty, and only the wrong-password path
   writes.
3. **Lockout.** The lockout attempt revokes all active sessions with actor
   `SYSTEM`, and the revocation commits despite the failure result.
4. **Concurrent logins.** Logins for the same user on two instances are
   serialized, and all succeed with distinct hashes.
5. **Login vs password change.**
   - Login wins: its session is revoked by the password change.
   - Change wins: the login verifies against the new hash and fails with the
     old password.
6. **Login vs lockout.** A concurrent login and lockout never leave an active
   session created with the old state.
7. **Password change.** It revokes every session, including the caller's;
   validation then returns `SESSION_REVOKED`.
8. **Unlock.** No access token issued before the lock validates after
   unlock or after the lock expires.
9. **Logout.** It is idempotent: a second call produces no event. Another
   user's session returns `SESSION_NOT_FOUND`.
10. **Administrative revocation.** It requires `SESSION_REVOKE`; non-admins
    receive `ACCESS_DENIED`.
11. **Hash reservations.** A duplicate reservation returns false; a concurrent
    duplicate waits and then returns false; update, delete and truncate are
    rejected.
12. **Hash reuse.** A consumed hash can never be inserted as a current hash
    (foreign key plus registry).
13. **Expiration.** It applies at the exact instant (`now == expiresAt` →
    expired), for both refresh and absolute expiration.
14. **Access token lifetime.** `exp` never exceeds the effective session
    expiration.
15. **Validation rejections.** A mismatched subject, revoked, expired or
    unknown session, inactive user, or missing or locked credentials are
    rejected, and every case is returned publicly as `AUTHENTICATION_FAILED`.
16. **Sensitive data.** No token, hash or password appears in logs, audit
    metadata, `toString()` or problem responses.
17. **Refresh token reuse.** The revocation is committed before the 401 is
    returned (rotation phase).
18. **Advisory lock.** It fails outside a transaction and is released on
    rollback.
19. **Deactivation.** It revokes every session, previously issued access
    tokens are rejected, and reactivation does not restore them; a new login
    works. (Smoke-tested in 6.19.8.11.)
20. **Concurrent login and deactivation.** No active session remains for an
    inactive user. (Smoke-tested, 15 iterations.)
21. **Concurrent deactivation of two administrators.** Exactly one succeeds
    and one administrator stays active. (Smoke-tested.)
22. **Lock timeout.** It returns a sanitized 503 within the bound, and login
    reports an ordinary failure. (Smoke-tested.)
23. **Hash freshness.** A hash reserved by another transaction cannot become
    current (V20). (Smoke-tested.)
24. **Infrastructure failures during token validation.** They return 5xx,
    never 401.

## Update 2026-12-18: HS256 with JWT_SECRET

Access tokens are now signed with HS256 using the `JWT_SECRET` environment
variable (at least 32 bytes) instead of an RS256 key pair. The backend is the
only issuer and the only verifier, so a public key brings nothing and the PEM
files only complicated deployment. The `kid` header and the
`JWT_KEY_ID` / `JWT_*_KEY_LOCATION` settings were removed; the decoder still
rejects any other algorithm. Rotating the secret signs out every access token,
which the BFF recovers from with the refresh token.
