package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Forgotten passwords: the BFF generates a temporary password, the backend
 * stores it and the BFF emails it.
 *
 * @param serviceKey           shared secret the BFF sends in
 *                             {@code X-Service-Key}; blank disables the
 *                             endpoint (every call is refused)
 * @param temporaryPasswordTtl how long a temporary password can be used to
 *                             sign in; default 30 minutes
 * @param reissueInterval      minimum time between two temporary passwords
 *                             for the same user; default 1 minute
 */
@ConfigurationProperties(prefix = "northgate.identity.password-reset")
public record PasswordResetProperties(
        String serviceKey,
        Duration temporaryPasswordTtl,
        Duration reissueInterval) {

    private static final int MINIMUM_SERVICE_KEY_LENGTH = 32;

    public PasswordResetProperties {

        if (serviceKey == null) {
            serviceKey = "";
        }

        if (!serviceKey.isBlank() && serviceKey.length() < MINIMUM_SERVICE_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "The password reset service key must have at least "
                            + MINIMUM_SERVICE_KEY_LENGTH + " characters");
        }

        if (temporaryPasswordTtl == null) {
            temporaryPasswordTtl = Duration.ofMinutes(30);
        }

        if (reissueInterval == null) {
            reissueInterval = Duration.ofMinutes(1);
        }

        if (temporaryPasswordTtl.compareTo(Duration.ofMinutes(5)) < 0
                || temporaryPasswordTtl.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException(
                    "Temporary password TTL must be between 5 minutes and 24 hours");
        }

        if (reissueInterval.isNegative() || reissueInterval.compareTo(temporaryPasswordTtl) >= 0) {
            throw new IllegalArgumentException(
                    "Reissue interval must be between zero and the temporary password TTL");
        }
    }

    @Override
    public String toString() {
        return "PasswordResetProperties[serviceKey=PROTECTED"
                + ", temporaryPasswordTtl=" + temporaryPasswordTtl
                + ", reissueInterval=" + reissueInterval + "]";
    }
}
