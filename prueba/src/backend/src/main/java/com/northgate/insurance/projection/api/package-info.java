/**
 * Operational API of the CQRS read model (ADR 0004, "Projection recovery"):
 * monitoring of stalled aggregates and replay of integration events into the
 * projections. Callers authorize the actor first.
 */
@org.springframework.modulith.NamedInterface("api")
package com.northgate.insurance.projection.api;
