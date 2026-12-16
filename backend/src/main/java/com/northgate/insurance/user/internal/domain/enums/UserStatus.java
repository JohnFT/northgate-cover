package com.northgate.insurance.user.internal.domain.enums;

public enum UserStatus {

    ACTIVE,
    INACTIVE;

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isInactive() {
        return this == INACTIVE;
    }
}