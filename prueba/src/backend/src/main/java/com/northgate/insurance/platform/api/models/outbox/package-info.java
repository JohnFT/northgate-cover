/**
 * Public outbox administration contract (ADR 0004, "Manual replay"). Exposes
 * envelope metadata only, never payloads.
 */
@org.springframework.modulith.NamedInterface("api")
package com.northgate.insurance.platform.api.models.outbox;
