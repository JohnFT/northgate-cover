package com.northgate.insurance.platform.internal.application.services.messaging;

import java.util.List;
import java.util.Optional;

/**
 * Decides whether a FAILED outbox message may be replayed through the generic
 * administrator endpoint (ADR 0004, "Manual replay").
 *
 * <p>
 * User and identity events are audit-only (approved decision 1): no
 * integration consumer and no queue binding exists for them, so replaying one
 * could only end in UNROUTABLE again, and any future consumer would receive
 * historical events it never agreed to. Such messages, including the schema-1
 * {@code user.*} rows that V23 retired with {@code RETIRED_ROUTE}, are kept
 * forever for inspection and are never replayable here. Making them
 * replayable requires a deliberate code change together with a real consumer
 * and binding.
 */
public final class OutboxReplayPolicy {

    /** Routing-key prefixes of modules whose events are audit-only. */
    public static final List<String> AUDIT_ONLY_ROUTING_PREFIXES = List.of("user.", "identity.");

    /** Marker written by V23 into {@code last_error} of retired rows. */
    public static final String RETIRED_ROUTE_MARKER = "RETIRED_ROUTE";

    private OutboxReplayPolicy() {
    }

    /**
     * @return empty if the message may be replayed, otherwise the reason it may
     *         not
     */
    public static Optional<String> rejectionReason(String routingKey, String lastError) {

        if (lastError != null && lastError.startsWith(RETIRED_ROUTE_MARKER)) {
            return Optional.of("The message was retired (" + RETIRED_ROUTE_MARKER
                    + "): its route has no integration consumer");
        }

        if (routingKey != null && AUDIT_ONLY_ROUTING_PREFIXES.stream().anyMatch(routingKey::startsWith)) {
            return Optional.of("Routing key " + routingKey
                    + " belongs to an audit-only module and has no integration consumer");
        }

        return Optional.empty();
    }

    public static boolean isReplayable(String routingKey, String lastError) {
        return rejectionReason(routingKey, lastError).isEmpty();
    }
}
