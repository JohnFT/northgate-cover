package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.util.List;
import java.util.function.Function;

import com.northgate.insurance.projection.internal.application.models.ProjectionPage;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Zero-based page of results with a stable sort order and an exact total count")
public record PageResponse<T>(
        @Schema(description = "Items of this page") List<T> content,
        @Schema(description = "Zero-based page index", example = "0") int page,
        @Schema(description = "Requested page size", example = "20") int size,
        @Schema(description = "Total matching items", example = "42") long totalElements,
        @Schema(description = "Total pages", example = "3") long totalPages) {

    public static <S, T> PageResponse<T> of(ProjectionPage<S> page, Function<S, T> mapper) {
        return new PageResponse<>(
                page.content().stream().map(mapper).toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages());
    }
}
