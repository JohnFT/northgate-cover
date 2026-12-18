package com.northgate.simple.identity.common.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;
import com.northgate.simple.shared.exception.ApiException;

/**
 * Stateless tokens signed with HS256. The access token carries the roles; the
 * refresh token only the user and the absolute end of the session, and every
 * refresh issues a new one. Simplification: a refresh token is not revoked on
 * logout, it just expires (the BFF drops it).
 */
@Component
public class TokenService {

    public static final String ROLES = "roles";
    public static final String MUST_CHANGE_PASSWORD = "pwd_change";
    public static final String TYPE = "typ";
    public static final String ACCESS = "access";
    private static final String REFRESH = "refresh";
    private static final String SESSION_EXPIRES_AT = "sess_exp";

    private final JwtEncoder encoder;
    private final NimbusJwtDecoder refreshDecoder;
    private final SimpleProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, SecretKey jwtKey, SimpleProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
        this.refreshDecoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        this.refreshDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(),
                token -> REFRESH.equals(token.getClaimAsString(TYPE)) ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
    }

    /** A new session: its absolute end is fixed now. */
    public SessionTokens open(User user, UserCredentials credentials) {
        // Whole seconds: the refresh token carries it as epoch seconds.
        return issue(user, credentials,
                clock.instant().truncatedTo(ChronoUnit.SECONDS).plus(properties.jwt().sessionTtl()));
    }

    public SessionTokens issue(User user, UserCredentials credentials, Instant sessionExpiresAt) {
        Instant now = clock.instant();
        Instant accessExpiresAt = min(now.plus(properties.jwt().accessTtl()), sessionExpiresAt);
        var access = JwtClaimsSet.builder()
                .issuer("northgate-simple")
                .subject(user.id().toString())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .claim(TYPE, ACCESS)
                .claim(ROLES, credentials.roles().stream().sorted().toList())
                .claim(MUST_CHANGE_PASSWORD, credentials.passwordChangeRequired())
                .build();
        var refresh = JwtClaimsSet.builder()
                .issuer("northgate-simple")
                .subject(user.id().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(min(now.plus(properties.jwt().refreshTtl()), sessionExpiresAt))
                .claim(TYPE, REFRESH)
                .claim(SESSION_EXPIRES_AT, sessionExpiresAt.getEpochSecond())
                .build();
        return new SessionTokens(user.id(), encode(access), accessExpiresAt,
                accessExpiresAt.getEpochSecond() - now.getEpochSecond(), encode(refresh), sessionExpiresAt,
                credentials.passwordChangeRequired());
    }

    /** The session a refresh token belongs to; 401 when it is invalid or expired. */
    public RefreshClaims readRefresh(String token) {
        try {
            var jwt = refreshDecoder.decode(token);
            Number sessionEnd = jwt.getClaim(SESSION_EXPIRES_AT);
            return new RefreshClaims(UUID.fromString(jwt.getSubject()), Instant.ofEpochSecond(sessionEnd.longValue()));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "The session is no longer valid");
        }
    }

    private String encode(JwtClaimsSet claims) {
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    public record SessionTokens(UUID userId, String accessToken, Instant accessExpiresAt, long expiresIn,
            String refreshToken, Instant sessionExpiresAt, boolean passwordChangeRequired) {
    }

    public record RefreshClaims(UUID userId, Instant sessionExpiresAt) {
    }
}
