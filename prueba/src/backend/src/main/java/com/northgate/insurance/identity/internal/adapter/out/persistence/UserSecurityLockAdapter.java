package com.northgate.insurance.identity.internal.adapter.out.persistence;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.northgate.insurance.identity.internal.application.exceptions.SecurityLockUnavailableException;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.user.api.models.UserId;

/**
 * PostgreSQL transaction-scoped advisory lock keyed by user.
 *
 * <p>
 * {@code pg_advisory_xact_lock(namespace, key)} is held by the database
 * session until the transaction commits or rolls back, so it coordinates every
 * backend instance sharing the database, needs no existing row and is
 * re-entrant within the transaction. Advisory locks take part in PostgreSQL
 * deadlock detection.
 *
 * <p>
 * The key is {@link java.util.UUID#hashCode()} of the user identifier, whose
 * algorithm is specified by the JDK and therefore identical on every instance.
 * Two users may share a key; that only serializes their operations and never
 * weakens mutual exclusion.
 *
 * <p>
 * <b>Bounded wait.</b> The wait is limited by setting {@code lock_timeout}
 * for the lock statement only ({@code set_config(..., true)} is
 * transaction-local) and restoring the previous value afterwards, so other
 * statements of the transaction keep their configured behavior. A timeout
 * (SQLSTATE 55P03) or deadlock (40P01) aborts the PostgreSQL transaction; it is
 * reported as {@link SecurityLockUnavailableException} and the caller's
 * transaction rolls back. No retry happens here: the aborted transaction
 * cannot continue, and a retry must start a new transaction.
 */
public class UserSecurityLockAdapter
        implements UserSecurityLockInterface {

    /** Advisory lock namespace reserved for user security operations. */
    static final int USER_SECURITY_LOCK_NAMESPACE = 0x55534543;

    /** lock_not_available (lock timeout) and deadlock_detected. */
    private static final Set<String> LOCK_FAILURE_STATES = Set.of("55P03", "40P01");

    private static final ResultSetExtractor<Void> IGNORE_RESULT = resultSet -> null;

    private final JdbcTemplate jdbcTemplate;

    private final String lockTimeout;

    public UserSecurityLockAdapter(
            JdbcTemplate jdbcTemplate,
            Duration lockTimeout) {

        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);

        Objects.requireNonNull(lockTimeout, "Lock timeout is required");

        if (lockTimeout.isNegative() || lockTimeout.isZero()) {
            throw new IllegalArgumentException("Lock timeout must be positive");
        }

        this.lockTimeout = lockTimeout.toMillis() + "ms";
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire(UserId userId) {

        Objects.requireNonNull(userId, "User ID is required");

        // A transaction-scoped advisory lock acquired outside a real
        // transaction would be released as soon as the statement completes.
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {

            throw new IllegalStateException(
                    "User security lock requires an active transaction");
        }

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
                    USER_SECURITY_LOCK_NAMESPACE,
                    userId.value().hashCode());

        } catch (DataAccessException exception) {

            if (!isLockFailure(exception)) {
                throw exception;
            }

            // The transaction is aborted; restoring the setting is neither
            // possible nor needed.
            throw new SecurityLockUnavailableException(exception);
        }

        jdbcTemplate.query(
                "SELECT set_config('lock_timeout', ?, true)",
                IGNORE_RESULT,
                previousTimeout);
    }

    private static boolean isLockFailure(DataAccessException exception) {

        if (exception instanceof PessimisticLockingFailureException) {
            return true;
        }

        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {

            if (cause instanceof SQLException sqlException
                    && LOCK_FAILURE_STATES.contains(sqlException.getSQLState())) {
                return true;
            }
        }

        return false;
    }
}
