package com.northgate.insurance.quotation.internal.domain.valueobject;

import com.northgate.insurance.rating.api.models.BusinessType;

public record BusinessInformation(String name, BusinessType businessType) {

    public BusinessInformation {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Business name is requierd.");
        }
        if (businessType == null) {
            throw new IllegalAccessError("Business type is required.");
        }

        name = name.strip();
    }

}
