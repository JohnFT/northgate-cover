package com.northgate.insurance.platform.internal.adapters.out.persistence.idempotency;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.northgate.insurance.platform.internal.application.exceptions.IdempotencyClaimConflictException;
import com.northgate.insurance.platform.internal.application.exceptions.IdempotencyLockUnavailableException;
import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyRecord;
import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyScope;
import com.northgate.insurance.platform.internal.application.models.idempotency.RequestFingerprint;
import com.northgate.insurance.platform.internal.application.models.idempotency.StoredResponse;
import com.northgate.insurance.platform.internal.application.ports.IdempotencyRepositoryInterface;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * JDBC adapter for {@code write_model.idempotency_records}.
 *
 * <p>
 * JDBC instead of JPA on purpose: the protocol depends on the exact order of
 * statements (lock, lookup, claim) and on the row count of
 * {@code INSERT … ON CONFLICT DO NOTHING}. A JPA entity would be flushed at an
 * arbitrary later point and cached in the persistence context. The statements
 * run on the connection of the surrounding JPA transaction.
 *
 * <p>
 * <b>Scope lock.</b> {@code pg_advisory_xact_lock(namespace, key)} with the
 * namespace {@value #IDEMPOTENCY_LOCK_NAMESPACE} ("IDMP") and a 32-bit key
 * taken from SHA-256 of actor, operation and idempotency key. It coordinates
 * every instance sharing the database, needs no row, and is released at
 * commit or rollback, including when the process dies. Two scopes may share a
 * key; that only serializes them. The wait is bounded by setting
 * {@code lock_timeout} transaction-locally for the lock statement only.
 */
public class IdempotencyRepositoryAdapter implements IdempotencyRepositoryInterface {

    static final int IDEMPOTENCY_LOCK_NAMESPACE = 0x49444D50;

    /** lock_not_available (lock timeout) and deadlock_detected. */
    private static final Set<String> LOCK_FAILURE_STATES = Set.of("55P03", "40P01");

    /** serialization_failure and deadlock_detected. */
    private static final Set<String> CLAIM_CONFLICT_STATES = Set.of("40001", "40P01");

    private static final ResultSetExtractor<Void> IGNORE_RESULT = resultSet -> null;

    private static final TypeReference<LinkedHashMap<String, String>> HEADERS_TYPE = new TypeReference<>() {
    };

    private static final String SELECT_COMPLETED = """
            SELECT record_id, request_fingerprint, fingerprint_version,
                   response_status, response_content_type, response_headers::text AS response_headers,
                   response_body, created_at, expires_at
            FROM write_model.idempotency_records
            WHERE actor_id = ?
              AND operation = ?
              AND idempotency_key = ?
              AND response_status IS NOT NULL
            """;

    private static final String DELETE_EXPIRED_FOR_SCOPE = """
            DELETE FROM write_model.idempotency_records
            WHERE actor_id = ?
              AND operation = ?
              AND idempotency_key = ?
              AND expires_at <= ?
            """;

    private static final String INSERT_CLAIM = """
            INSERT INTO write_model.idempotency_records (
                record_id, actor_id, operation, idempotency_key,
                request_fingerprint, fingerprint_version, created_at, expires_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (actor_id, operation, idempotency_key) DO NOTHING
            """;

    private static final String COMPLETE_CLAIM = """
            UPDATE write_model.idempotency_records
            SET response_status = ?,
                response_headers = ?::jsonb,
                response_content_type = ?,
                response_body = ?,
                completed_at = ?
            WHERE record_id = ?
              AND response_status IS NULL
            """;

    private static final String DELETE_EXPIRED_BATCH = """
            DELETE FROM write_model.idempotency_records
            WHERE record_id IN (
                SELECT record_id
                FROM write_model.idempotency_records
                WHERE expires_at <= ?
                ORDER BY expires_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED)
            """;

    private final JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper;

    private final String lockTimeout;

    public IdempotencyRepositoryAdapter(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            Duration lockTimeout) {

        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
        this.objectMapper = Objects.requireNonNull(objectMapper);

        Objects.requireNonNull(lockTimeout, "Lock timeout is required");

        if (lockTimeout.isNegative() || lockTimeout.isZero()) {
            throw new IllegalArgumentException("Lock timeout must be positive");
        }

        this.lockTimeout = lockTimeout.toMillis() + "ms";
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquireScopeLock(IdempotencyScope scope) {

        Objects.requireNonNull(scope, "Scope is required");

        // A transaction-scoped advisory lock outside a real transaction would
        // be released as soon as the statement completes.
        requireActualTransaction();

        var previousTimeout = jdbcTemplate.queryForObject(
                "SELECT current_setting('lock_timeout')",
                String.class);

        jdbcTemplate.query(
                "SELECT set_config('lock_timeout', ?, true)",
                IGNORE_RESULT,
                lockTimeout);

        try {

            jdbcTemplate.query(
                    "SELECT pg_advisory_xact_lock(?, ?)",
                    IGNORE_RESULT,
                    IDEMPOTENCY_LOCK_NAMESPACE,
                    lockKey(scope));

        } catch (DataAccessException exception) {

            if (!hasSqlState(exception, LOCK_FAILURE_STATES)
                    && !(exception instanceof PessimisticLockingFailureException)) {
                throw exception;
            }

            // The transaction is aborted; it cannot continue.
            throw new IdempotencyLockUnavailableException(exception);
        }

        jdbcTemplate.query(
                "SELECT set_config('lock_timeout', ?, true)",
                IGNORE_RESULT,
                previousTimeout);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<IdempotencyRecord> findCompleted(IdempotencyScope scope) {

        Objects.requireNonNull(scope, "Scope is required");

        var records = jdbcTemplate.query(
                SELECT_COMPLETED,
                (resultSet, row) -> toRecord(resultSet, scope),
                scope.actorId(),
                scope.operation().code(),
                scope.key().value());

        return records.stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void claim(
            UUID recordId,
            IdempotencyScope scope,
            RequestFingerprint fingerprint,
            Instant createdAt,
            Instant expiresAt,
            boolean replaceExpired,
            Instant now) {

        Objects.requireNonNull(recordId, "Record id is required");
        Objects.requireNonNull(scope, "Scope is required");
        Objects.requireNonNull(fingerprint, "Fingerprint is required");

        requireActualTransaction();

        int inserted;

        try {

            if (replaceExpired) {

                jdbcTemplate.update(
                        DELETE_EXPIRED_FOR_SCOPE,
                        scope.actorId(),
                        scope.operation().code(),
                        scope.key().value(),
                        utc(now));
            }

            inserted = jdbcTemplate.update(
                    INSERT_CLAIM,
                    recordId,
                    scope.actorId(),
                    scope.operation().code(),
                    scope.key().value(),
                    fingerprint.value(),
                    (short) fingerprint.formatVersion(),
                    utc(createdAt),
                    utc(expiresAt));

        } catch (DataAccessException exception) {

            // Under REPEATABLE_READ an ON CONFLICT insert (or the delete of an
            // expired record) that meets a row committed after this
            // transaction's snapshot raises a serialization failure. The
            // transaction is aborted; no further statement is executed here.
            if (hasSqlState(exception, CLAIM_CONFLICT_STATES)) {

                throw new IdempotencyClaimConflictException(
                        "Idempotency scope was claimed by a concurrent transaction",
                        exception);
            }

            throw exception;
        }

        if (inserted != 1) {

            // A committed record exists that the lookup did not return. The
            // statement did not fail, but the transaction is not reused:
            // the executor rolls it back and retries.
            throw new IdempotencyClaimConflictException(
                    "Idempotency scope is already claimed");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(
            UUID recordId,
            StoredResponse response,
            Instant completedAt) {

        Objects.requireNonNull(recordId, "Record id is required");
        Objects.requireNonNull(response, "Response is required");

        var updated = jdbcTemplate.update(
                COMPLETE_CLAIM,
                (short) response.status(),
                objectMapper.writeValueAsString(response.headers()),
                response.contentType(),
                response.body(),
                utc(completedAt),
                recordId);

        if (updated != 1) {
            throw new IllegalStateException(
                    "Idempotency claim is not held by this transaction");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int deleteExpired(Instant now, int batchSize) {

        Objects.requireNonNull(now, "Current time is required");

        return jdbcTemplate.update(
                DELETE_EXPIRED_BATCH,
                utc(now),
                batchSize);
    }

    private IdempotencyRecord toRecord(
            ResultSet resultSet,
            IdempotencyScope scope) throws SQLException {

        var headersJson = resultSet.getString("response_headers");

        Map<String, String> headers = headersJson == null
                ? Map.of()
                : objectMapper.readValue(headersJson, HEADERS_TYPE);

        return new IdempotencyRecord(
                resultSet.getObject("record_id", UUID.class),
                scope,
                new RequestFingerprint(
                        resultSet.getString("request_fingerprint"),
                        resultSet.getShort("fingerprint_version")),
                new StoredResponse(
                        resultSet.getShort("response_status"),
                        headers,
                        resultSet.getString("response_content_type"),
                        resultSet.getString("response_body")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("expires_at", OffsetDateTime.class).toInstant());
    }

    /** First 32 bits of SHA-256(actor | operation | key); identical on every JVM. */
    static int lockKey(IdempotencyScope scope) {

        var material = scope.actorId()
                + "|" + scope.operation().code()
                + "|" + scope.key();

        try {

            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));

            return ByteBuffer.wrap(digest).getInt();

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static OffsetDateTime utc(Instant instant) {

        return OffsetDateTime.ofInstant(
                Objects.requireNonNull(instant, "Timestamp is required"),
                ZoneOffset.UTC);
    }

    private static void requireActualTransaction() {

        if (!TransactionSynchronizationManager.isActualTransactionActive()) {

            throw new IllegalStateException(
                    "Idempotency persistence requires an active transaction");
        }
    }

    private static boolean hasSqlState(Throwable exception, Set<String> states) {

        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {

            if (cause instanceof SQLException sqlException
                    && states.contains(sqlException.getSQLState())) {
                return true;
            }
        }

        return false;
    }
}
