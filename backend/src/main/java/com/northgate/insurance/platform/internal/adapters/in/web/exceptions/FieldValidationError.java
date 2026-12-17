package com.northgate.insurance.platform.internal.adapters.in.web.exceptions;

import java.util.Objects;

public record FieldValidationError(

        String field,

        String code,

        String message

) {

    public FieldValidationError {

        Objects.requireNonNull(
                field,
                "Field is required");

        Objects.requireNonNull(
                code,
                "Validation code is required");

        Objects.requireNonNull(
                message,
                "Validation message is required");
    }
}