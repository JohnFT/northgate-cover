package com.northgate.insurance.identity.api.models;

public enum Permission {
    // Agent Management
    AGENT_CREATE,
    AGENT_READ,
    AGENT_UPDATE,
    AGENT_ACTIVATE,
    AGENT_DEACTIVATE,

    CREDENTIALS_CREATE,
    PASSWORD_CHANGE,
    CREDENTIALS_UNLOCK,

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

    // Audit Management
    AUDIT_READ
}
