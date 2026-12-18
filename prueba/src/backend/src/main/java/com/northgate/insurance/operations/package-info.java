/**
 * Operations (ADR 0004): authorized administrative endpoints for the
 * transactional outbox (inspection, manual replay) and the CQRS read model
 * (stalled aggregates, checkpoints, rebuild).
 *
 * <p>
 * It exists so that {@code platform} and {@code projection} never depend on
 * {@code identity}: identity already depends on {@code platform::api}, and
 * authorization belongs at the web boundary. This module owns no data and no
 * business rules; it only authorizes, orchestrates and audits.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Operations", allowedDependencies = {
        "shared",
        "shared::audit",
        "shared::exceptions",
        "shared::messaging",
        "platform::api",
        "projection::api",
        "identity::api",
        "user::api" })
package com.northgate.insurance.operations;
