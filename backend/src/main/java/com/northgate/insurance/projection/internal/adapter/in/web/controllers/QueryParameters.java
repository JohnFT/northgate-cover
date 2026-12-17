package com.northgate.insurance.projection.internal.adapter.in.web.controllers;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/** Validation of query-string parameters into RFC 9457 VALIDATION_ERROR problems. */
final class QueryParameters {

    static final int MAX_TEXT_FILTER_LENGTH = 100;

    private QueryParameters() {
    }

    static PageQuery page(Integer page, Integer size, int defaultSize, int maxSize) {

        int resolvedPage = page == null ? 0 : page;
        int resolvedSize = size == null ? defaultSize : size;

        if (resolvedPage < 0) {
            throw invalid("page", "must be zero or greater");
        }

        if (resolvedSize < 1 || resolvedSize > maxSize) {
            throw invalid("size", "must be between 1 and " + maxSize);
        }

        return new PageQuery(resolvedPage, resolvedSize);
    }

    static <E extends Enum<E>> E enumValue(String parameter, String value, Class<E> type) {

        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalid(parameter, "must be one of " + Arrays.stream(type.getEnumConstants())
                    .map(Enum::name)
                    .collect(Collectors.joining(", ")));
        }
    }

    static String text(String parameter, String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        if (value.length() > MAX_TEXT_FILTER_LENGTH) {
            throw invalid(parameter, "must not exceed " + MAX_TEXT_FILTER_LENGTH + " characters");
        }

        return value.strip();
    }

    static BusinessException invalid(String parameter, String message) {
        return new BusinessException(
                ErrorCode.VALIDATION_ERROR,
                "Invalid query parameter '" + parameter + "': " + message,
                Map.of("parameter", parameter));
    }
}
