package com.northgate.insurance.identity.internal.adapter.in.web.dto.responses;

import java.util.Arrays;
import java.util.List;

import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;

/**
 * A role and the permissions it grants, in {@link Permission} declaration
 * order.
 */
public record RoleResponse(Role role, List<Permission> permissions) {

    public static RoleResponse of(Role role) {
        return new RoleResponse(
                role,
                Arrays.stream(Permission.values()).filter(role::hasPermission).toList());
    }
}
