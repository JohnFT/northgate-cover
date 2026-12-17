package com.northgate.insurance.shared.exceptions;

import java.util.Map;
import java.util.Objects;

public class BusinessException extends RuntimeException {

    private final ErrorCode code;

    private final Map<String, Object> metadata;

    public BusinessException(
            ErrorCode code,
            String message) {

        this(code, message, Map.of(), null);
    }

    public BusinessException(
            ErrorCode code,
            String message,
            Throwable cause) {

        this(code, message, Map.of(), cause);
    }

    public BusinessException(
            ErrorCode code,
            String message,
            Map<String, Object> metadata) {

        this(code, message, metadata, null);
    }

    public BusinessException(
            ErrorCode code,
            String message,
            Map<String, Object> metadata,
            Throwable cause) {

        super(
                Objects.requireNonNull(
                        message,
                        "Error message is required"),
                cause);

        this.code = Objects.requireNonNull(
                code,
                "Error code is required");

        this.metadata = Map.copyOf(
                Objects.requireNonNull(
                        metadata,
                        "Error metadata is required"));
    }

    public ErrorCode getCode() {
        return code;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }
}