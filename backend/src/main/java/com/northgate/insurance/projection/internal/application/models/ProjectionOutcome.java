package com.northgate.insurance.projection.internal.application.models;

/**
 * What happened to one delivered event. Every outcome is final for that
 * delivery: the transport may acknowledge the message once
 * {@code process} returns. Failures are reported by exceptions instead, and
 * then nothing was committed.
 */
public enum ProjectionOutcome {

    /** The event completed one or more aggregate versions, which were applied. */
    APPLIED,

    /** The event was durably staged; its version is incomplete or not next. */
    STAGED,

    /** The consumer had already accepted this event id. Nothing changed. */
    DUPLICATE,

    /** The event's aggregate version was already applied. Nothing changed. */
    STALE
}
