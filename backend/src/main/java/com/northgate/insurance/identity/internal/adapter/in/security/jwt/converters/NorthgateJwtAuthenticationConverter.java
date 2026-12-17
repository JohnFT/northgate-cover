package com.northgate.insurance.identity.internal.adapter.in.security.jwt.converters;

import java.util.Objects;
import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.internal.adapter.in.security.authentication.NorthgateAuthenticationToken;
import com.northgate.insurance.identity.internal.adapter.security.jwt.JwtClaims;
import com.northgate.insurance.identity.internal.application.models.ValidatedSession;
import com.northgate.insurance.identity.internal.application.services.SessionValidationService;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Turns a verified access token into an authenticated principal.
 *
 * <p>
 * The session referenced by {@code sid} is validated against the write model
 * on every request, and authorities are resolved server-side; role or
 * permission claims in the token are never trusted. The principal is the
 * {@link UserId} returned by the validation.
 *
 * <p>
 * Only the rejections produced by {@link SessionValidationService} (and
 * malformed {@code sub}/{@code sid} claims) are reported as invalid tokens.
 * Any other failure, such as an unavailable database, is raised as an
 * {@link AuthenticationServiceException}, which the authentication entry
 * point reports as an internal error rather than as invalid credentials.
 */
public class NorthgateJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final SessionValidationService sessionValidationService;

    private final AuthorizationServiceInterface authorizationService;

    public NorthgateJwtAuthenticationConverter(
            SessionValidationService sessionValidationService,
            AuthorizationServiceInterface authorizationService) {

        this.sessionValidationService = Objects.requireNonNull(sessionValidationService);

        this.authorizationService = Objects.requireNonNull(authorizationService);
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {

        Objects.requireNonNull(jwt);

        var subject = extractUserId(jwt);
        var sessionId = extractSessionId(jwt);

        var session = validate(sessionId, subject);

        try {

            var authorities = authorizationService
                    .getPermissions(session.userId())
                    .stream()
                    .map(permission -> new SimpleGrantedAuthority(
                            permission.name()))
                    .toList();

            return NorthgateAuthenticationToken.authenticated(
                    session.userId(),
                    session.sessionId(),
                    session.passwordChangeRequired(),
                    authorities);

        } catch (RuntimeException exception) {

            throw internalFailure(exception);
        }
    }

    private ValidatedSession validate(
            SessionId sessionId,
            UserId subject) {

        try {

            return sessionValidationService.validate(
                    sessionId,
                    subject);

        } catch (BusinessException exception) {

            if (isSessionRejection(exception.getCode())) {
                throw authenticationFailed();
            }

            throw internalFailure(exception);

        } catch (RuntimeException exception) {

            throw internalFailure(exception);
        }
    }

    private UserId extractUserId(Jwt jwt) {

        try {

            String subject = jwt.getSubject();

            return UserId.of(subject);

        } catch (IllegalArgumentException
                | NullPointerException exception) {

            throw authenticationFailed();
        }
    }

    private SessionId extractSessionId(Jwt jwt) {

        try {

            return SessionId.of(
                    UUID.fromString(
                            jwt.getClaimAsString(
                                    JwtClaims.SESSION_ID)));

        } catch (IllegalArgumentException
                | NullPointerException exception) {

            throw authenticationFailed();
        }
    }

    /** The rejections {@link SessionValidationService#validate} produces. */
    private static boolean isSessionRejection(ErrorCode code) {

        return switch (code) {

            case AUTHENTICATION_FAILED,
                    SESSION_NOT_FOUND,
                    SESSION_EXPIRED,
                    SESSION_REVOKED,
                    SESSION_NOT_ACTIVE ->
                true;

            default -> false;
        };
    }

    private static OAuth2AuthenticationException authenticationFailed() {

        return new OAuth2AuthenticationException(
                new OAuth2Error(
                        "invalid_token",
                        "Authentication failed",
                        null));
    }

    private static AuthenticationServiceException internalFailure(
            RuntimeException cause) {

        return new AuthenticationServiceException(
                "Access token session validation failed",
                cause);
    }
}
