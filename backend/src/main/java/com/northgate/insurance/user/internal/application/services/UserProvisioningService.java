package com.northgate.insurance.user.internal.application.services;

import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.DocumentType;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.application.mappers.UserAuditEventMapper;
import com.northgate.insurance.user.internal.application.mappers.UserIntegrationEventMapper;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.domain.aggregates.User;
import com.northgate.insurance.user.security.UserProvisioningInterface;

/**
 * Creates users, on behalf of the system or of an authorized actor. Uniqueness is checked explicitly and
 * the database constraints remain the safety net for concurrent creation; both
 * report the same {@code USER_ALREADY_EXISTS} without naming the collision.
 */
public class UserProvisioningService implements UserProvisioningInterface {

    private static final String DUPLICATE_MESSAGE =
            "A user with the same identifying information already exists";

    private final UserRepositoryInterface repository;
    private final EventProcessorInterface eventProcessor;
    private final UserAuditEventMapper auditMapper;
    private final UserIntegrationEventMapper integrationMapper;

    public UserProvisioningService(
            UserRepositoryInterface repository,
            EventProcessorInterface eventProcessor,
            UserAuditEventMapper auditMapper,
            UserIntegrationEventMapper integrationMapper) {

        this.repository = Objects.requireNonNull(repository);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UserId provisionBySystem(
            String username,
            String email,
            String firstName,
            String lastName,
            String idNumber,
            String reason,
            Instant now,
            EventProcessingContext context) {

        return save(
                () -> User.createBySystem(
                        username, normalized(username, email, idNumber), firstName, lastName,
                        idNumber, reason, now),
                context);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UserId provision(
            String username,
            String email,
            String firstName,
            String lastName,
            DocumentType idType,
            String idNumber,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context) {

        Objects.requireNonNull(performedBy, "Actor is required");
        Objects.requireNonNull(idType, "Document type is required");
        Objects.requireNonNull(now, "Operation date is required");

        return save(
                () -> User.create(
                        username, normalized(username, email, idNumber), firstName, lastName,
                        performedBy, idType, idNumber, reason, now),
                context);
    }

    /**
     * Rejects a username, email or identification number already in use, and
     * returns the email as stored.
     */
    private String normalized(String username, String email, String idNumber) {

        Objects.requireNonNull(username, "Username is required");
        Objects.requireNonNull(idNumber, "Identification number is required");

        String normalizedEmail = User.normalizeEmail(email);

        if (repository.existsByUsername(username.strip())
                || (normalizedEmail != null && repository.existsByEmail(normalizedEmail))
                || repository.existsByDocumentNumber(idNumber.strip())) {

            throw new BusinessException(
                    ErrorCode.USER_ALREADY_EXISTS,
                    DUPLICATE_MESSAGE);
        }

        return normalizedEmail;
    }

    private UserId save(Supplier<User> creation, EventProcessingContext context) {

        Objects.requireNonNull(context, "Event processing context is required");

        User user = creation.get();

        repository.save(user);

        eventProcessor.process(
                user.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);

        return user.getId();
    }
}
