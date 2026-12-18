package com.northgate.insurance.identity.internal.adapter.in.web.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Checks the shared secret the BFF sends to the endpoints only it may call.
 * The comparison takes the same time wherever the keys differ. With no key
 * configured every call is refused.
 */
public class ServiceKeyVerifier {

    public static final String HEADER = "X-Service-Key";

    private final byte[] expected;

    public ServiceKeyVerifier(String serviceKey) {
        this.expected = serviceKey == null
                ? new byte[0]
                : serviceKey.getBytes(StandardCharsets.UTF_8);
    }

    /** @throws BusinessException {@code ACCESS_DENIED} unless the key matches */
    public void verify(String presented) {

        boolean valid = expected.length > 0
                && presented != null
                && MessageDigest.isEqual(
                        expected,
                        presented.getBytes(StandardCharsets.UTF_8));

        if (!valid) {
            throw new BusinessException(
                    ErrorCode.ACCESS_DENIED,
                    "Access denied");
        }
    }

    @Override
    public String toString() {
        return "ServiceKeyVerifier[PROTECTED]";
    }
}
