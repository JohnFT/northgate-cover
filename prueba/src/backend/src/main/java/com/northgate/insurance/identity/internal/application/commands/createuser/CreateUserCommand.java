package com.northgate.insurance.identity.internal.application.commands.createuser;

import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.DocumentType;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Creates a user with credentials and roles. The identification number is
 * also the initial password (see {@link CreateUserCommandHandler}). The reason
 * is the audit reason, set by the caller.
 */
public record CreateUserCommand(
        String username,
        String email,
        String firstName,
        String lastName,
        DocumentType idType,
        String idNumber,
        Set<Role> roles,
        UserId performedBy,
        String reason) {

    public CreateUserCommand {
        roles = Set.copyOf(Objects.requireNonNull(roles, "Roles are required"));
    }

    @Override
    public String toString() {
        return "CreateUserCommand[PROTECTED]";
    }
}
