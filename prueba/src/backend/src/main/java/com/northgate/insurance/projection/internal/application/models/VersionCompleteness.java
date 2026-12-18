package com.northgate.insurance.projection.internal.application.models;

import java.util.Objects;

/** Evaluation of the staged events of one aggregate version. */
public record VersionCompleteness(State state, String reason) {

    public enum State {
        /** Every required event is present: the version can be applied. */
        COMPLETE,
        /** More events are expected (missing sequence or event type). */
        INCOMPLETE,
        /** The events can never form a valid version (contract violation). */
        INVALID
    }

    public VersionCompleteness {
        Objects.requireNonNull(state, "State is required");
        Objects.requireNonNull(reason, "Reason is required");
    }

    public static VersionCompleteness complete() {
        return new VersionCompleteness(State.COMPLETE, "complete");
    }

    public static VersionCompleteness incomplete(String reason) {
        return new VersionCompleteness(State.INCOMPLETE, reason);
    }

    public static VersionCompleteness invalid(String reason) {
        return new VersionCompleteness(State.INVALID, reason);
    }

    public boolean isComplete() {
        return state == State.COMPLETE;
    }

    public boolean isIncomplete() {
        return state == State.INCOMPLETE;
    }

    public boolean isInvalid() {
        return state == State.INVALID;
    }
}
