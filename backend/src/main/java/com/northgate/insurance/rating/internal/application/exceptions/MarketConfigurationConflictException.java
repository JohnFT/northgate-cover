package com.northgate.insurance.rating.internal.application.exceptions;

import com.northgate.insurance.rating.api.models.MarketConfigurationId;

public class MarketConfigurationConflictException extends RuntimeException {

    public MarketConfigurationConflictException(MarketConfigurationId id) {
        super("Market configuration " + id + " already exists with different values."
                + "Register a new version instead.");
    }

}
