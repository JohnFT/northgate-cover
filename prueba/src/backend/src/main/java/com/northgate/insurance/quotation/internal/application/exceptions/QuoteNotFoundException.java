package com.northgate.insurance.quotation.internal.application.exceptions;

import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class QuoteNotFoundException extends BusinessException {

    public QuoteNotFoundException(QuoteId quoteId) {

        super(
                ErrorCode.QUOTE_NOT_FOUND,
                "Quote not found: " + quoteId.value());
    }
}