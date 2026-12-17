package com.northgate.insurance.projection.internal.application.models;

import java.util.Set;

/**
 * Logical projection consumers. The consumer name scopes the inbox,
 * checkpoints and staged events, so two projections of the same events never
 * share deduplication or ordering state.
 *
 * <p>
 * {@link #aggregateType()} is the <b>storage key</b> written to the
 * {@code aggregate_type} column of checkpoints and staged events. Like the
 * consumer name it is persisted and must never change, otherwise existing
 * checkpoints would be orphaned and their aggregates re-projected from
 * version 1.
 *
 * <p>
 * {@link #acceptsAggregateType(String)} lists the aggregate type identifiers
 * producers have used. Quotes were published as {@code "Quote"} in schema 1
 * and as {@code "QUOTE"} from schema 2 (ADR 0004); both map to the same
 * checkpoint.
 */
public enum ProjectionConsumer {

    QUOTE_SUMMARY("quote-summary-projection", "Quote", Set.of("Quote", "QUOTE")),

    POLICY_READ_MODEL("policy-read-model-projection", "POLICY", Set.of("POLICY"));

    private final String consumerName;

    private final String aggregateType;

    private final Set<String> acceptedAggregateTypes;

    ProjectionConsumer(String consumerName, String aggregateType, Set<String> acceptedAggregateTypes) {
        this.consumerName = consumerName;
        this.aggregateType = aggregateType;
        this.acceptedAggregateTypes = acceptedAggregateTypes;
    }

    public String consumerName() {
        return consumerName;
    }

    /** Persisted storage key; see the class documentation. */
    public String aggregateType() {
        return aggregateType;
    }

    public boolean acceptsAggregateType(String producedAggregateType) {
        return acceptedAggregateTypes.contains(producedAggregateType);
    }
}
