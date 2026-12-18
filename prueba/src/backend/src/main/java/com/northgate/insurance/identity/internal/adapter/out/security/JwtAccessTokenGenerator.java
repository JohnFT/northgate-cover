package com.northgate.insurance.identity.internal.adapter.out.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtEncodingException;

import com.northgate.insurance.identity.internal.application.models.AccessToken;
import com.northgate.insurance.identity.internal.application.ports.AccessTokenGeneratorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Issues RS256 access tokens. Expiration is capped at the expiration passed by
 * the caller, which must be the effective session expiration. Signing failures
 * are reported as {@code ACCESS_TOKEN_GENERATION_FAILED}, which the HTTP layer
 * reports as a generic internal error.
 */
public class JwtAccessTokenGenerator
        implements AccessTokenGeneratorInterface {

    private final JwtEncoder jwtEncoder;

    private final Clock clock;

    private final String issuer;

    private final String audience;

    private final String keyId;

    private final Duration accessTokenTtl;

    public JwtAccessTokenGenerator(
            JwtEncoder jwtEncoder,
            Clock clock,
            String issuer,
            String audience,
            String keyId,
            Duration accessTokenTtl) {

        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.issuer = issuer;
        this.audience = audience;
        this.keyId = keyId;
        this.accessTokenTtl = accessTokenTtl;
    }

    @Override
    public AccessToken generate(
            UserId userId,
            UUID sessionId,
            Instant sessionExpiresAt) {

        Objects.requireNonNull(userId);
        Objects.requireNonNull(sessionId);
        Objects.requireNonNull(sessionExpiresAt);

        // 1. Capture issuance time

        var issuedAt = clock.instant()
                .truncatedTo(ChronoUnit.SECONDS);

        // 2. Calculate expiration

        var expiresAt = issuedAt.plus(accessTokenTtl);

        if (sessionExpiresAt.isBefore(expiresAt)) {
            expiresAt = sessionExpiresAt;
        }

        expiresAt = expiresAt.truncatedTo(ChronoUnit.SECONDS);

        if (!expiresAt.isAfter(issuedAt)) {

            throw new BusinessException(
                    ErrorCode.SESSION_EXPIRED,
                    "Authentication session has expired");
        }

        // 3. Build JWT header

        var header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .keyId(keyId)
                .type("at+jwt")
                .build();

        // 4. Build JWT claims

        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.value().toString())
                .audience(List.of(audience))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString())
                .build();

        // 5. Encode and sign JWT

        Jwt jwt;

        try {

            jwt = jwtEncoder.encode(
                    JwtEncoderParameters.from(
                            header,
                            claims));

        } catch (JwtEncodingException exception) {

            throw new BusinessException(
                    ErrorCode.ACCESS_TOKEN_GENERATION_FAILED,
                    "Access token generation failed",
                    exception);
        }

        // 6. Return application model

        return new AccessToken(
                jwt.getTokenValue(),
                issuedAt,
                expiresAt);
    }
}