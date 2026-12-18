package com.northgate.insurance.policy.internal.domain.valuobjects;

import java.util.Objects;

import com.northgate.insurance.rating.api.models.BusinessType;

public record BusinessInformation(String name,
        BusinessType businessType) {

    public BusinessInformation {
        Objects.requireNonNull(name);
        Objects.requireNonNull(businessType);

        name = name.strip();

        if (name.isBlank()) {
            throw new IllegalArgumentException(
                    "Business name must not be blank");
        }

        if (name.length() > 255) {
            throw new IllegalArgumentException(
                    "Business name must not exceed 255 characters");
        }
    }
}
