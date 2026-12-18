package com.northgate.insurance.identity.internal.application.commands.logout;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHasherInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenSessionResolver;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;

public class LogoutCommandHandler {

    private final RefreshTokenHasherInterface tokenHasher;

    private final RefreshTokenSessionResolver sessionResolver;

    private final UserSecurityLockInterface userSecurityLock;

    private final AuthenticationSessionRepositoryInterface sessionRepository;

    private final EventProcessorInterface eventProcessor;

    private final IdentityAuditEventMapper auditEventMapper;

    private final IdentityIntegrationEventMapper integrationEventMapper;

    private final Clock clock;

    public LogoutCommandHandler(
            RefreshTokenHasherInterface tokenHasher,
            RefreshTokenSessionResolver sessionResolver,
            UserSecurityLockInterface userSecurityLock,
            AuthenticationSessionRepositoryInterface sessionRepository,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditEventMapper,
            IdentityIntegrationEventMapper integrationEventMapper,
            Clock clock) {

        this.tokenHasher = tokenHasher;
        this.sessionResolver = sessionResolver;
        this.userSecurityLock = userSecurityLock;
        this.sessionRepository = sessionRepository;
        this.eventProcessor = eventProcessor;
        this.auditEventMapper = auditEventMapper;
        this.integrationEventMapper = integrationEventMapper;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void handle(
            LogoutCommand command,
            EventProcessingContext context) {

        var presentedHash = tokenHasher.hash(
                command.refreshToken());

        var reference = sessionResolver.resolve(presentedHash);

        if (reference.isEmpty()) {
            return;
        }

        var sessionReference = reference.get();

        userSecurityLock.acquire(
                sessionReference.userId());

        var session = sessionRepository.findByIdForUpdate(
                sessionReference.sessionId());

        if (session.isEmpty()) {
            return;
        }

        var authenticationSession = session.get();

        var now = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        if (!authenticationSession.getUserId()
                .equals(sessionReference.userId())) {

            throw new IllegalStateException(
                    "Authentication session owner mismatch");
        }

        if (!authenticationSession.isActive(now)) {
            return;
        }

        if (!authenticationSession.getRefreshTokenHash()
                .equals(presentedHash)) {
            return;
        }

        authenticationSession.revoke(
                authenticationSession.getUserId(),
                SessionRevocationReason.USER_LOGOUT,
                now);

        sessionRepository.save(authenticationSession);

        eventProcessor.process(
                authenticationSession.pullDomainEvents(),
                context,
                auditEventMapper,
                integrationEventMapper);
    }
}