package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.user.api.models.UserId;

public interface AdministratorProtectionRepositoryInterface {
    void acquireLock();

    boolean existsOtherActiveAdministrator(UserId userId);

    /** Whether any active user holds the ADMIN role. */
    boolean existsActiveAdministrator();

    /** Whether any user, active or not, holds the ADMIN role. */
    boolean existsAdministratorAccount();
}
