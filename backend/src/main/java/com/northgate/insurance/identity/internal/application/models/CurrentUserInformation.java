package com.northgate.insurance.identity.internal.application.models;

import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.UserId;

public record CurrentUserInformation(

        UserId userId,

        String username,

        String email,

        String firstName,

        String lastName,

        String fullName,

        Set<Role> roles,

        Set<Permission> permissions,

        boolean passwordChangeRequired

) {

    public CurrentUserInformation {

        Objects.requireNonNull(userId);
        Objects.requireNonNull(username);
        Objects.requireNonNull(firstName);
        Objects.requireNonNull(lastName);
        Objects.requireNonNull(fullName);

        roles = Set.copyOf(roles);

        permissions = Set.copyOf(permissions);
    }
}