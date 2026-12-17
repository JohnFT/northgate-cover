package com.northgate.insurance.projection.internal.application.models;

/** Zero-based offset page request with a bounded size. */
public record PageQuery(int page, int size) {

    public static final int MAX_SIZE = 200;

    public PageQuery {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }

        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and " + MAX_SIZE);
        }
    }

    public long offset() {
        return Math.multiplyExact((long) page, size);
    }
}
