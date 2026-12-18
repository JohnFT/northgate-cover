package com.northgate.insurance.platform.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * The idempotency scope lock could not be acquired within the configured
 * timeout (another request with the same actor, operation and key is still
 * running), or the wait ended in a deadlock. The transaction is aborted and
 * rolled back. Reported as a sanitized 503; the client may retry with the
 * same key and will then receive the committed result.
 */
public class IdempotencyLockUnavailableException extends BusinessException {

    public IdempotencyLockUnavailableException(Throwable cause) {

        super(
                ErrorCode.SERVICE_UNAVAILABLE,
                "The request is still being processed",
                cause);
    }
}
