/**
 * CQRS read model (Phase 6.22, ADR 0003, ADR 0004).
 *
 * <p>
 * Builds query-optimized views exclusively from integration events
 * ({@code shared::messaging}). It never reads write model tables, never calls
 * other modules' internals, never executes business commands and never emits
 * domain events. The RabbitMQ listeners (inbound messaging adapter) call
 * {@code ProjectionEventProcessorInterface}; the application layer stays
 * transport independent. The read-only REST API authorizes callers through
 * {@code identity::api} only.
 */
@org.springframework.modulith.ApplicationModule(displayName = "CQRS Projections", allowedDependencies = {
        "shared",
        "shared::messaging",
        "shared::exceptions",
        "identity::api",
        "user::api" })
package com.northgate.insurance.projection;
