package com.northgate.insurance.quotation.internal.domain.valueobject;

import java.util.Objects;

import com.northgate.insurance.rating.api.models.BusinessType;

public record BusinessInformation(String name, BusinessType businessType) {

    public BusinessInformation {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Business name is requierd.");
        }
        Objects.requireNonNull(
                businessType,
                "Business type is required");

        name = name.strip();
    }

}
