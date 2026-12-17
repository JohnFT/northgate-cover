package com.northgate.insurance.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyKey;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

class IdempotencyKeyTest {

    @Test
    void acceptsCanonicalUuidV4() {

        var key = IdempotencyKey.parse("3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f");

        assertThat(key.toString()).isEqualTo("3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f");
    }

    @Test
    void normalizesUppercaseHexadecimal() {

        var key = IdempotencyKey.parse("3F2C8A1E-6B4D-4C2A-9E1F-0A1B2C3D4E5F");

        assertThat(key.toString()).isEqualTo("3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f");
        assertThat(key).isEqualTo(IdempotencyKey.parse("3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void rejectsMissingKey(String value) {

        assertInvalid(value);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "3f2c8a1e-6b4d-1c2a-9e1f-0a1b2c3d4e5f", // version 1
            "3f2c8a1e-6b4d-7c2a-9e1f-0a1b2c3d4e5f", // version 7
            "3f2c8a1e-6b4d-4c2a-ce1f-0a1b2c3d4e5f", // Microsoft variant
            "00000000-0000-0000-0000-000000000000", // nil
            "{3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f}",
            "urn:uuid:3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f",
            "3f2c8a1e6b4d4c2a9e1f0a1b2c3d4e5f",
            " 3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5f",
            "3f2c8a1e-6b4d-4c2a-9e1f-0a1b2c3d4e5g",
            "not-a-key" })
    void rejectsMalformedKey(String value) {

        assertInvalid(value);
    }

    private static void assertInvalid(String value) {

        assertThatThrownBy(() -> IdempotencyKey.parse(value))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }
}
