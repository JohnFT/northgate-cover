package com.northgate.insurance.identity.api.interfaces;

import java.util.Set;

import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.user.api.models.UserId;

public interface AuthorizationServiceInterface {

        boolean hasPermission(
                        UserId userId,
                        Permission permission);

        Set<Permission> getPermissions(UserId userId);

        void requirePermission(
                        UserId userId,
                        Permission permission);
}
