package com.northgate.insurance.identity.internal.application.queries.getcurrentuser;

import java.time.Clock;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.internal.application.models.CurrentUserInformation;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;

public class GetCurrentUserQueryHandler {

    private final UserServiceInterface userService;

    private final UserCredentialsRepositoryInterface credentialsRepository;

    private final AuthorizationServiceInterface authorizationService;

    private final Clock clock;

    public GetCurrentUserQueryHandler(
            UserServiceInterface userService,
            UserCredentialsRepositoryInterface credentialsRepository,
            AuthorizationServiceInterface authorizationService,
            Clock clock) {

        this.userService = userService;
        this.credentialsRepository = credentialsRepository;
        this.authorizationService = authorizationService;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CurrentUserInformation handle(
            GetCurrentUserQuery query) {

        var user = userService.findById(query.userId())
                .filter(information -> information.active())
                .orElseThrow(this::authenticationFailed);

        var credentials = credentialsRepository
                .findById(query.userId())
                .orElseThrow(this::authenticationFailed);

        var now = clock.instant();

        if (credentials.isLocked(now)) {
            throw authenticationFailed();
        }

        var permissions = authorizationService
                .getPermissions(query.userId());

        return new CurrentUserInformation(
                user.id(),
                user.username(),
                user.email(),
                user.firstName(),
                user.lastName(),
                user.fullName(),
                credentials.getRoles(),
                permissions,
                credentials.isPasswordChangeRequired());
    }

    private BusinessException authenticationFailed() {

        return new BusinessException(
                ErrorCode.AUTHENTICATION_FAILED,
                "Authentication failed");
    }
}