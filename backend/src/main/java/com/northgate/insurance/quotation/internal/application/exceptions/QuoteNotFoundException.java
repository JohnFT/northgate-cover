package com.northgate.insurance.quotation.internal.application.exceptions;

import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;

public class QuoteNotFoundException extends RuntimeException {

    public QuoteNotFoundException(QuoteId quoteId) {
        super("Quote not found: " + quoteId.value());
    }

}
