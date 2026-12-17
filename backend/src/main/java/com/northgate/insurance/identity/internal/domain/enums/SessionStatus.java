package com.northgate.insurance.identity.internal.domain.enums;

public enum SessionStatus {

    ACTIVE,

    EXPIRED,

    REVOKED;

    public boolean allowsRefresh() {
        return this == ACTIVE;
    }

    public boolean isTerminal() {
        return this == EXPIRED
                || this == REVOKED;
    }
}