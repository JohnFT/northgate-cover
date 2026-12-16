package com.northgate.insurance.platform.internal.adapters.out.persistence.enums;

public enum OutboxStatus {
    PENDING,
    PROCESSING,
    PUBLISHED,
    FAILED
}
