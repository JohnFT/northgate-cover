package com.northgate.insurance.platform.internal.application.ports;

import java.util.Map;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;
import com.northgate.insurance.platform.internal.application.models.idempotency.RequestFingerprint;

/** Deterministic SHA-256 fingerprint of the business meaning of a request. */
public interface RequestFingerprintGeneratorInterface {

    RequestFingerprint generate(
            IdempotencyOperation operation,
            Map<String, Object> resourceIdentifiers,
            Object payload);
}
