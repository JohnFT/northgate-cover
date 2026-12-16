package com.northgate.insurance.identity.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.AuthorizationDeniedException;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;

public class AuthorizationService
        implements AuthorizationServiceInterface {

    private final UserServiceInterface agentService;
    private final UserCredentialsRepositoryInterface repository;
    private final Clock clock;

    public AuthorizationService(
            UserServiceInterface agentService,
            UserCredentialsRepositoryInterface repository,
            Clock clock) {
        this.agentService = Objects.requireNonNull(agentService);
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public Set<Permission> getPermissions(UserId userId) {
        Objects.requireNonNull(
                userId,
                "Agent ID is required");

        Instant now = this.clock.instant();

        return this.agentService
                .findById(userId)
                .filter(UserInformation::active)
                .flatMap(agent -> this.repository.findById(agent.id()))
                .filter(credentials -> credentials.isUnlocked(now))
                .map(credentials -> credentials.getPermissions())
                .orElseGet(Set::of);
    }

    @Override
    public boolean hasPermission(
            UserId userId,
            Permission permission) {
        Objects.requireNonNull(
                permission,
                "Permission is required");

        return getPermissions(userId)
                .contains(permission);
    }

    @Override
    public void requirePermission(
            UserId userId,
            Permission permission) {
        if (!hasPermission(userId, permission)) {
            throw new AuthorizationDeniedException();
        }
    }
}