package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.user.api.models.UserId;

public interface AdministratorProtectionRepositoryInterface {
    void acquireLock();

    boolean existsOtherActiveAdministrator(UserId userId);
}
