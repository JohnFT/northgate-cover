package com.northgate.simple.identity.common.service;

import static com.northgate.simple.identity.common.model.Permission.*;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.northgate.simple.identity.common.model.Permission;
import com.northgate.simple.shared.constants.Enums.Role;

/** Role → permissions, the same table as the main backend. */
public final class RolePermissionService {

    private static final Map<Role, Set<Permission>> PERMISSIONS = Map.of(
            Role.ADMIN, EnumSet.of(USER_CREATE, USER_READ, USER_UPDATE, USER_ACTIVATE, USER_DEACTIVATE, ROLE_ASSIGN,
                    ROLE_REVOKE, QUOTE_CREATE, QUOTE_READ, QUOTE_APPROVE, QUOTE_REJECT, POLICY_ISSUE, POLICY_READ,
                    POLICY_ENDORSE, POLICY_CANCEL, POLICY_WITHDRAW_CANCELLATION, CREDENTIALS_CREATE,
                    PASSWORD_CHANGE, CREDENTIALS_UNLOCK, SESSION_REVOKE, AUDIT_READ, OUTBOX_READ, OUTBOX_REPLAY,
                    PROJECTION_ADMINISTER, MARKET_MANAGE),
            Role.AGENT, EnumSet.of(QUOTE_CREATE, QUOTE_READ, POLICY_ISSUE, POLICY_READ, POLICY_ENDORSE,
                    POLICY_CANCEL, POLICY_WITHDRAW_CANCELLATION),
            Role.RISK_ANALYST, EnumSet.of(QUOTE_CREATE, QUOTE_READ, QUOTE_APPROVE, QUOTE_REJECT, POLICY_READ));

    private RolePermissionService() {
    }

    public static List<String> permissions(Role role) {
        return PERMISSIONS.get(role).stream().map(Enum::name).sorted().toList();
    }

    /** Union of the permissions of the given role names; unknown names grant nothing. */
    public static List<String> permissions(Collection<String> roles) {
        var granted = EnumSet.noneOf(Permission.class);
        for (String role : roles) {
            for (Role known : Role.values()) {
                if (known.name().equals(role)) {
                    granted.addAll(PERMISSIONS.get(known));
                }
            }
        }
        return granted.stream().map(Enum::name).sorted().toList();
    }
}
