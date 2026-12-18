package com.northgate.insurance.platform.api.models.idempotency;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Client-supplied idempotency key: a UUID version 4 with the standard
 * (RFC 4122 / RFC 9562) variant, in canonical 8-4-4-4-12 form.
 *
 * <p>
 * Uppercase hexadecimal digits are accepted and normalized to lowercase. No
 * other representation (braces, URN prefix, missing hyphens, surrounding
 * whitespace) is accepted, and a key is never generated on the client's
 * behalf.
 */
public record IdempotencyKey(UUID value) {

    public static final String HEADER_NAME = "Idempotency-Key";

    private static final Pattern UUID_V4 = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-4[0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$");

    public IdempotencyKey {

        Objects.requireNonNull(value, "Idempotency key is required");

        if (value.version() != 4 || value.variant() != 2) {
            throw new IllegalArgumentException(
                    "Idempotency key must be a UUID version 4");
        }
    }

    /**
     * Parses the raw {@value #HEADER_NAME} header value.
     *
     * @throws BusinessException {@link ErrorCode#INVALID_REQUEST} (HTTP 400)
     *                           when the value is missing, blank or malformed.
     *                           The message never echoes the value.
     */
    public static IdempotencyKey parse(String rawValue) {

        if (rawValue == null || rawValue.isBlank()) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "The " + HEADER_NAME + " header is required");
        }

        if (rawValue.length() != 36 || !UUID_V4.matcher(rawValue).matches()) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "The " + HEADER_NAME + " header must be a UUID version 4");
        }

        return new IdempotencyKey(UUID.fromString(rawValue));
    }

    /** Canonical lowercase representation. */
    @Override
    public String toString() {
        return value.toString();
    }
}
