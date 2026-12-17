package com.northgate.insurance.user.security;

import java.time.Instant;

import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Changes a user's status inside the caller's transaction.
 *
 * <p>
 * Callers must already hold the user's security lock in a READ_COMMITTED
 * transaction, have checked authorization and administrator protection, and
 * revoke the user's sessions in the same transaction. The Identity module's
 * deactivation and activation handlers are the only supported callers; do not
 * expose these operations through any other path.
 */
public interface UserStatusManagementInterface {

    /**
     * @throws com.northgate.insurance.shared.exceptions.BusinessException
     *         {@code USER_NOT_FOUND} or {@code USER_ALREADY_INACTIVE}
     */
    void deactivate(
            UserId userId,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context);

    /**
     * @throws com.northgate.insurance.shared.exceptions.BusinessException
     *         {@code USER_NOT_FOUND} or {@code USER_ALREADY_ACTIVE}
     */
    void activate(
            UserId userId,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context);
}
