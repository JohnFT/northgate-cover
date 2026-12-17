/**
 * Public HTTP idempotency contract (ADR 0002). Consuming modules build an
 * {@link com.northgate.insurance.platform.api.models.idempotency.IdempotencyRequest}
 * at their web boundary and run the business command through
 * {@link com.northgate.insurance.platform.api.interfaces.IdempotencyExecutorInterface}.
 */
@org.springframework.modulith.NamedInterface("api")
package com.northgate.insurance.platform.api.models.idempotency;
