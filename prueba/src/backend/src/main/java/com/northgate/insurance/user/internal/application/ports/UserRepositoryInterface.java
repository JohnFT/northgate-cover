package com.northgate.insurance.user.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.aggregates.User;

/**
 * Persistence port for the User aggregate.
 *
 * <p>
 * <b>Pending: user creation.</b> No CreateUserCommandHandler exists yet. When it
 * is implemented it must:
 * <ul>
 * <li>Check {@link #existsByUsername(String)} and
 * {@link #existsByDocumentNumber(String)} explicitly before creating the user,
 * and reject either collision with {@code USER_ALREADY_EXISTS}.</li>
 * <li>Use a public message that does not say which identifier collided, so
 * that identification numbers cannot be enumerated.</li>
 * <li>Keep relying on {@link #save(User)} as the safety net for concurrent
 * requests: the database uniqueness constraints on username and identification
 * number remain authoritative, and the adapter translates their violations
 * into {@code USER_ALREADY_EXISTS}.</li>
 * </ul>
 */
public interface UserRepositoryInterface {

    Optional<User> findById(UserId userId);

    Optional<User> findByUsername(String username);

    /** @param email a normalized address, see {@link User#normalizeEmail} */
    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    /** @param email a normalized address, see {@link User#normalizeEmail} */
    boolean existsByEmail(String email);

    boolean existsByDocumentNumber(String documentNumber);

    void save(User user);
}
