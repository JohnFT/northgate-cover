package com.northgate.insurance.shared.exceptions;

public class ConcurrentModificationException extends RuntimeException {
    public ConcurrentModificationException(String aggregateType,
            String aggregateId) {
        super(
                "Concurrent modification detected for "
                        + aggregateType
                        + " with ID "
                        + aggregateId);
    }
}
