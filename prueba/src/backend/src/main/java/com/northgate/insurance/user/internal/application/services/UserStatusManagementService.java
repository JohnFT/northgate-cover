package com.northgate.insurance.user.internal.application.services;

import java.time.Instant;
import java.util.Objects;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.security.UserStatusManagementInterface;
import com.northgate.insurance.user.internal.application.mappers.UserAuditEventMapper;
import com.northgate.insurance.user.internal.application.mappers.UserIntegrationEventMapper;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.domain.aggregates.User;

/**
 * Applies status changes requested by the Identity module. Runs only inside
 * the caller's transaction, so the user change, its audit record and its
 * Outbox message commit together with the caller's session revocations.
 */
public class UserStatusManagementService
        implements UserStatusManagementInterface {

    private final UserRepositoryInterface repository;
    private final EventProcessorInterface eventProcessor;
    private final UserAuditEventMapper auditMapper;
    private final UserIntegrationEventMapper integrationMapper;

    public UserStatusManagementService(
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
    public void deactivate(
            UserId userId,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context) {

        var user = load(userId);

        user.deactivate(performedBy, reason, now);

        persist(user, context);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void activate(
            UserId userId,
            UserId performedBy,
            String reason,
            Instant now,
            EventProcessingContext context) {

        var user = load(userId);

        user.activate(performedBy, reason, now);

        persist(user, context);
    }

    private User load(UserId userId) {

        Objects.requireNonNull(userId, "User ID is required");

        return repository
                .findById(userId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.USER_NOT_FOUND,
                        "User not found"));
    }

    private void persist(
            User user,
            EventProcessingContext context) {

        Objects.requireNonNull(context, "Event context is required");

        repository.save(user);

        eventProcessor.process(
                user.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);
    }
}
