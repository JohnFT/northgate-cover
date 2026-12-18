package com.northgate.insurance.quotation.internal.domain.service;

import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfiguration;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class QuoteReviewService {
    public ReviewStatus evaluate(InsuredValue insuredValue, MarketConfiguration marketConfiguration) {
        if (insuredValue == null || marketConfiguration == null) {
            throw new IllegalArgumentException("Insured Value and market configuration are required");
        }

        if (!marketConfiguration.currency().equals(insuredValue.currency())) {
            throw new BusinessException(
                    ErrorCode.INVALID_CURRENCY,
                    "Insured value currency does not match market currency");
        }

        boolean requiredReviews = insuredValue.amount().compareTo(marketConfiguration.manualReviewThreshold()) > 0;

        return requiredReviews ? ReviewStatus.PENDING : ReviewStatus.NOT_REQUIRED;
    }

}
