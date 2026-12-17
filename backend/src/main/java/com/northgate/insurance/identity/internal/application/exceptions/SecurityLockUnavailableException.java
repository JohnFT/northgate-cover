package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * The per-user security lock could not be acquired within the configured
 * timeout, or the wait ended in a deadlock. PostgreSQL aborts the transaction
 * in both cases, so the whole operation is rolled back and nothing it wrote is
 * kept. Reported as a sanitized 503; clients may retry with backoff.
 */
public class SecurityLockUnavailableException extends BusinessException {

    public SecurityLockUnavailableException(Throwable cause) {

        super(
                ErrorCode.SERVICE_UNAVAILABLE,
                "Security operation is temporarily unavailable",
                cause);
    }
}
