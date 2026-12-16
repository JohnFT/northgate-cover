package com.northgate.insurance.identity.internal.application.services;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.exceptions.LastAdministratorException;
import com.northgate.insurance.identity.internal.application.ports.AdministratorProtectionRepositoryInterface;
import com.northgate.insurance.user.api.models.UserId;

public class AdministratorProtectionService {

    private final AdministratorProtectionRepositoryInterface repository;

    public AdministratorProtectionService(
            AdministratorProtectionRepositoryInterface repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public void acquireLock() {
        this.repository.acquireLock();
    }

    public void ensureAnotherAdministratorExists(
            UserId userId) {
        Objects.requireNonNull(userId, "User ID is required");

        if (!this.repository.existsOtherActiveAdministrator(userId)) {
            throw new LastAdministratorException();
        }
    }
}