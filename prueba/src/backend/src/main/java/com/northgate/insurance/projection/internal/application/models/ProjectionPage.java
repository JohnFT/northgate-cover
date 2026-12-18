package com.northgate.insurance.projection.internal.application.models;

import java.util.List;
import java.util.function.Function;

public record ProjectionPage<T>(
        List<T> content,
        int page,
        int size,
        long totalElements) {

    public ProjectionPage {
        content = List.copyOf(content);

        if (totalElements < 0) {
            throw new IllegalArgumentException("Total elements cannot be negative");
        }
    }

    public long totalPages() {
        return totalElements == 0 ? 0 : (totalElements + size - 1) / size;
    }

    public <R> ProjectionPage<R> map(Function<T, R> mapper) {
        return new ProjectionPage<>(
                content.stream().map(mapper).toList(),
                page,
                size,
                totalElements);
    }
}
