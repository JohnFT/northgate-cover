package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.user.api.models.UserId;

/**
 * Serializes security-sensitive operations on one user across concurrent
 * requests and backend instances.
 *
 * <p>
 * The lock is held until the surrounding transaction ends and is re-entrant
 * within it. Callers must:
 * <ul>
 * <li>run in an active transaction with READ_COMMITTED isolation, so that
 * statements executed after the lock is granted observe every change committed
 * by the previous holder;</li>
 * <li>acquire it before loading the user, the credentials or any session of
 * that user, so that no stale entity is cached in the persistence context;</li>
 * <li>acquire it before any session row lock (lock order: user security lock,
 * then credentials, then sessions ordered by identifier);</li>
 * <li>obtain the operation timestamp only after acquiring it.</li>
 * </ul>
 */
public interface UserSecurityLockInterface {

    void acquire(UserId userId);
}
