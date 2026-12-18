package com.northgate.insurance.user.security;

import java.time.Instant;

import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.user.api.models.DocumentType;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Restricted contract for creating users on behalf of the system.
 *
 * <p>
 * Only Identity uses it: for the administrator bootstrap, before any human
 * actor exists ({@link #provisionBySystem}), and when an administrator creates
 * a user together with its credentials ({@link #provision}). It performs no
 * authorization: Identity checks the actor's permissions first, which is why
 * it is exposed only through the restricted {@code user::security} named
 * interface.
 *
 * <p>
 * Callers must hold an active READ_COMMITTED transaction; the user, its audit
 * record and its Outbox message are written in that transaction.
 */
public interface UserProvisioningInterface {

    /**
     * Creates an active user attributed to {@code SYSTEM}.
     *
     * @param email optional; the user can also sign in with it
     *
     * @throws com.northgate.insurance.shared.exceptions.BusinessException with
     *         {@code USER_ALREADY_EXISTS} if the username, the email or the
     *         identification number is taken; the message does not say which. Existing users
     *         are never modified.
     */
    UserId provisionBySystem(
            String username,
            String email,
            String firstName,
            String lastName,
            String idNumber,
            String reason,
            Instant now,
            EventProcessingContext context);

    /**
     * Creates an active user attributed to {@code performedBy}, who must
     * already be authorized ({@code USER_CREATE}).
     *
     * @param email optional; the user can also sign in with it
     *
     * @throws com.northgate.insurance.shared.exceptions.BusinessException with
     *         {@code USER_ALREADY_EXISTS} if the username, the email or the
     *         identification number is taken; the message does not say which
     */
    UserId provision(
            String username,
            String email,
            String firstName,
            String lastName,
            DocumentType idType,
            String idNumber,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context);
}
