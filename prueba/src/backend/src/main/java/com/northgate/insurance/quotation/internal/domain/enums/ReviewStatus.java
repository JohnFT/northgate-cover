package com.northgate.insurance.quotation.internal.domain.enums;

public enum ReviewStatus {
    NOT_REQUIRED,
    PENDING,
    APPROVED,
    REJECTED;

    public boolean allowsIssuance() {
        return this == NOT_REQUIRED || this == APPROVED;
    }
}
