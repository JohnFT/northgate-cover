package com.northgate.insurance.platform.internal.application.models.idempotency;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Lowercase hexadecimal SHA-256 digest of the canonical request
 * representation, together with the canonicalization format version that
 * produced it. Fingerprints of different versions are never considered equal.
 */
public record RequestFingerprint(String value, int formatVersion) {

    private static final Pattern SHA_256_HEX = Pattern.compile("^[a-f0-9]{64}$");

    public RequestFingerprint {

        Objects.requireNonNull(value, "Fingerprint is required");

        if (!SHA_256_HEX.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Fingerprint must be a lowercase SHA-256 hex digest");
        }

        if (formatVersion < 1) {
            throw new IllegalArgumentException(
                    "Fingerprint format version must be positive");
        }
    }

    @Override
    public String toString() {
        return "RequestFingerprint[v" + formatVersion + "]";
    }
}
