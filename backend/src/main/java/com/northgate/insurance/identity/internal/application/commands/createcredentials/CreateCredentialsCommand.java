package com.northgate.insurance.identity.internal.application.commands.createcredentials;

import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.UserId;

public record CreateCredentialsCommand(
        UserId userId,
        String rawPassword,
        Set<Role> roles,
        UserId performedBy,
        String reason) {
    public CreateCredentialsCommand {
        roles = Set.copyOf(
                Objects.requireNonNull(roles, "Roles are required"));
    }

    @Override
    public String toString() {
        return "CreateCredentialsCommand[PROTECTED]";
    }
}