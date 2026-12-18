package com.northgate.simple.identity.common.service;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Signs the stateless access token (HS256). Subject = user id, "roles" and "pwd_change" claims. */
@Component
public class TokenService {

    public static final String ROLES = "roles";
    public static final String MUST_CHANGE_PASSWORD = "pwd_change";

    private final JwtEncoder encoder;
    private final SimpleProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, SimpleProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public Token issue(User user, UserCredentials credentials) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.jwt().ttl());
        var claims = JwtClaimsSet.builder()
                .issuer("northgate-simple")
                .subject(user.id().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("name", user.fullName())
                .claim(ROLES, credentials.roles().stream().sorted().toList())
                .claim(MUST_CHANGE_PASSWORD, credentials.passwordChangeRequired())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Token(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), expiresAt);
    }

    public record Token(String value, Instant expiresAt) {
    }
}
