package com.northgate.simple.shared.model;

import java.util.List;
import java.util.function.Function;

/** One page of results (PageResponse of the API). */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, long totalPages) {

    public static <T> PageResult<T> of(List<T> content, int page, int size, long total) {
        return new PageResult<>(content, page, size, total, (long) Math.ceil(total / (double) size));
    }

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(content.stream().map(mapper).toList(), page, size, totalElements, totalPages);
    }
}
