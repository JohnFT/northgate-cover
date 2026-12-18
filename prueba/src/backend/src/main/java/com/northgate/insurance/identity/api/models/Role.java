package com.northgate.insurance.identity.api.models;

import java.util.Set;

public enum Role {
    ADMIN(Set.of(
            Permission.USER_CREATE,
            Permission.USER_READ,
            Permission.USER_UPDATE,
            Permission.USER_ACTIVATE,
            Permission.USER_DEACTIVATE,
            Permission.ROLE_ASSIGN,
            Permission.ROLE_REVOKE,
            Permission.QUOTE_CREATE,
            Permission.QUOTE_READ,
            Permission.QUOTE_APPROVE,
            Permission.QUOTE_REJECT,
            Permission.POLICY_ISSUE,
            Permission.POLICY_READ,
            Permission.POLICY_ENDORSE,
            Permission.POLICY_CANCEL,
            Permission.POLICY_WITHDRAW_CANCELLATION,
            Permission.CREDENTIALS_CREATE,
            Permission.PASSWORD_CHANGE,
            Permission.CREDENTIALS_UNLOCK,
            Permission.SESSION_REVOKE,
            Permission.AUDIT_READ,
            Permission.OUTBOX_READ,
            Permission.OUTBOX_REPLAY,
            Permission.PROJECTION_ADMINISTER,
            Permission.MARKET_MANAGE)),

    AGENT(Set.of(
            Permission.QUOTE_CREATE,
            Permission.QUOTE_READ,
            Permission.POLICY_ISSUE,
            Permission.POLICY_READ,
            Permission.POLICY_ENDORSE,
            Permission.POLICY_CANCEL,
            Permission.POLICY_WITHDRAW_CANCELLATION)),

    RISK_ANALYST(Set.of(
            Permission.QUOTE_CREATE,
            Permission.QUOTE_READ,
            Permission.QUOTE_APPROVE,
            Permission.QUOTE_REJECT,
            Permission.POLICY_READ));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Set.copyOf(permissions);
    }

    public Set<Permission> getPermissions() {
        return this.permissions;
    }

    public boolean hasPermission(Permission permission) {
        return this.permissions.contains(permission);
    }
}
