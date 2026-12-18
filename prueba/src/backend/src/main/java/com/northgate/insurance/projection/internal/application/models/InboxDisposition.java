package com.northgate.insurance.projection.internal.application.models;

/** How an event was recorded in the inbox ({@code processed_events}). */
public enum InboxDisposition {

    /** Staged, and applied once its aggregate version was complete. */
    ACCEPTED,

    /** Its aggregate version had already been applied when it arrived. */
    STALE
}
