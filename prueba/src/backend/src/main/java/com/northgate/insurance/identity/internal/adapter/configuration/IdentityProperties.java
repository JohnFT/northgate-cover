package com.northgate.insurance.identity.internal.adapter.configuration;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.insurance.identity.internal.domain.valueobjects.AuthenticationPolicy;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordPolicy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@ConfigurationProperties(prefix = "northgate.identity")
public record IdentityProperties(
        Authentication authentication,
        Password password,
        Hashing hashing,
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Session session,
        Locking locking) {

    public IdentityProperties {
        Objects.requireNonNull(
                authentication,
                "Authentication configuration is required");

        Objects.requireNonNull(
                password,
                "Password configuration is required");

        Objects.requireNonNull(
                hashing,
                "Hashing configuration is required");

        if (locking == null) {
            locking = new Locking(null);
        }
    }

    /**
     * Bounded wait for the per-user security lock.
     *
     * @param userLockTimeout maximum time a transaction waits for the lock;
     *                        defaults to 5 seconds, must be between 100 ms and
     *                        60 seconds
     */
    public record Locking(Duration userLockTimeout) {

        private static final Duration DEFAULT_USER_LOCK_TIMEOUT = Duration.ofSeconds(5);

        public Locking {

            if (userLockTimeout == null) {
                userLockTimeout = DEFAULT_USER_LOCK_TIMEOUT;
            }

            if (userLockTimeout.compareTo(Duration.ofMillis(100)) < 0
                    || userLockTimeout.compareTo(Duration.ofSeconds(60)) > 0) {

                throw new IllegalArgumentException(
                        "User lock timeout must be between 100 ms and 60 s");
            }
        }
    }

    public record Authentication(
            int maxFailedAttempts,
            Duration lockDuration) {

        public AuthenticationPolicy toDomain() {
            return new AuthenticationPolicy(
                    maxFailedAttempts,
                    lockDuration);
        }
    }

    public record Password(
            int minimumLength,
            int maximumLength) {

        public PasswordPolicy toDomain() {
            return new PasswordPolicy(
                    minimumLength,
                    maximumLength);
        }
    }

    public record Hashing(
            int saltLength,
            int hashLength,
            int parallelism,
            int memory,
            int iterations) {

        public Hashing {
            if (saltLength < 16) {
                throw new IllegalArgumentException(
                        "Salt length must be at least 16 bytes");
            }

            if (hashLength < 32) {
                throw new IllegalArgumentException(
                        "Hash length must be at least 32 bytes");
            }

            if (parallelism < 1) {
                throw new IllegalArgumentException(
                        "Parallelism must be positive");
            }

            if (memory < 19456 || memory < 8L * parallelism) {
                throw new IllegalArgumentException(
                        "Invalid Argon2 memory configuration");
            }

            if (iterations < 2) {
                throw new IllegalArgumentException(
                        "Iterations must be at least 2");
            }
        }
    }

    public record Jwt(

            @NotBlank String issuer,

            @NotBlank String audience,

            @NotNull Duration accessTokenTtl,

            @NotNull Duration clockSkew,

            @NotBlank String secret

    ) {

        public Jwt {

            if (secret != null
                    && secret.getBytes(StandardCharsets.UTF_8).length < 32) {

                throw new IllegalArgumentException(
                        "JWT_SECRET must be at least 32 bytes (openssl rand -base64 48)");
            }

            if (accessTokenTtl != null
                    && (accessTokenTtl.isZero()
                            || accessTokenTtl.isNegative())) {

                throw new IllegalArgumentException(
                        "Access token TTL must be positive");
            }

            if (clockSkew != null && clockSkew.isNegative()) {

                throw new IllegalArgumentException(
                        "Clock skew cannot be negative");
            }

            if (accessTokenTtl != null
                    && clockSkew != null
                    && clockSkew.compareTo(accessTokenTtl) >= 0) {

                throw new IllegalArgumentException(
                        "Clock skew must be shorter than access token TTL");
            }
        }
    }

    public record Session(

            @NotNull Duration refreshTokenTtl,

            @NotNull Duration absoluteSessionTtl,

            @Min(32) @Max(64) int refreshTokenSize

    ) {

        public Session {

            if (refreshTokenTtl != null
                    && (refreshTokenTtl.isZero()
                            || refreshTokenTtl.isNegative())) {

                throw new IllegalArgumentException(
                        "Refresh token TTL must be positive");
            }

            if (absoluteSessionTtl != null
                    && (absoluteSessionTtl.isZero()
                            || absoluteSessionTtl.isNegative())) {

                throw new IllegalArgumentException(
                        "Absolute session TTL must be positive");
            }

            if (refreshTokenTtl != null
                    && absoluteSessionTtl != null
                    && refreshTokenTtl.compareTo(absoluteSessionTtl) > 0) {

                throw new IllegalArgumentException(
                        "Refresh token TTL cannot exceed absolute session TTL");
            }
        }
    }

}