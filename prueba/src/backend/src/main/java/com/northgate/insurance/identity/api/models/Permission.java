package com.northgate.insurance.identity.api.models;

public enum Permission {
    // USER Management
    USER_CREATE,
    USER_READ,
    USER_UPDATE,
    USER_ACTIVATE,
    USER_DEACTIVATE,

    CREDENTIALS_CREATE,
    PASSWORD_CHANGE,
    CREDENTIALS_UNLOCK,
    SESSION_REVOKE,

    // Identity Management
    ROLE_ASSIGN,
    ROLE_REVOKE,

    // Quotation Management
    QUOTE_CREATE,
    QUOTE_READ,
    QUOTE_APPROVE,
    QUOTE_REJECT,

    // Policy Management
    POLICY_ISSUE,
    POLICY_READ,
    POLICY_ENDORSE,
    POLICY_CANCEL,
    POLICY_WITHDRAW_CANCELLATION,

    // Rating (market configurations)
    MARKET_MANAGE,
    // Audit Management
    AUDIT_READ,

    // Operations (administrators only)
    OUTBOX_READ,
    OUTBOX_REPLAY,
    PROJECTION_ADMINISTER
}
