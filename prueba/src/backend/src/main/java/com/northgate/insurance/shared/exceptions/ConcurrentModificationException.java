package com.northgate.insurance.shared.exceptions;

public class ConcurrentModificationException
        extends BusinessException {

    public ConcurrentModificationException(String message) {

        super(
                ErrorCode.CONCURRENT_MODIFICATION,
                message);
    }

    public ConcurrentModificationException(
            String message,
            Throwable cause) {

        super(
                ErrorCode.CONCURRENT_MODIFICATION,
                message,
                cause);
    }
}