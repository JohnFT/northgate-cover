package com.northgate.insurance.projection.internal.adapter.in.messaging;

import java.sql.SQLException;
import java.util.Set;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionException;

/**
 * Transient versus permanent projection failures.
 *
 * <ul>
 * <li><b>Permanent</b> (dead-lettered at once): malformed envelopes,
 * unsupported contracts, payload violations and integrity violations
 * ({@link ProjectionException#isRetryable()} false), and any other
 * programming or data error.</li>
 * <li><b>Transient</b> (retried with bounded backoff, then
 * dead-lettered): lock timeouts, deadlocks and serialization failures
 * ({@link TransientDataAccessException}), lost connections, an unavailable
 * pool, query timeouts and failures to begin a transaction.</li>
 * </ul>
 */
public final class ProjectionFailureClassifier {

    /** Lock not available (lock_timeout), deadlock, serialization failure. */
    private static final Set<String> TRANSIENT_SQL_STATES = Set.of("55P03", "40P01", "40001", "57014", "53300");

    /** SQLSTATE class 08: connection exception. */
    private static final String CONNECTION_EXCEPTION_CLASS = "08";

    private ProjectionFailureClassifier() {
    }

    public static boolean isTransient(Throwable failure) {

        for (Throwable current = failure; current != null; current = current.getCause()) {

            if (current instanceof ProjectionException projectionException) {
                return projectionException.isRetryable();
            }

            if (current instanceof TransientDataAccessException
                    || current instanceof RecoverableDataAccessException
                    || current instanceof DataAccessResourceFailureException
                    || current instanceof QueryTimeoutException
                    || current instanceof CannotCreateTransactionException) {
                return true;
            }

            if (current instanceof SQLException sqlException && isTransientSqlState(sqlException.getSQLState())) {
                return true;
            }

            if (current.getCause() == current) {
                break;
            }
        }

        return false;
    }

    private static boolean isTransientSqlState(String sqlState) {
        return sqlState != null
                && (TRANSIENT_SQL_STATES.contains(sqlState) || sqlState.startsWith(CONNECTION_EXCEPTION_CLASS));
    }
}
