package com.northgate.insurance.quotation.api.interfaces;

import java.util.UUID;

import com.northgate.insurance.quotation.api.models.QuoteInformation;
import com.northgate.insurance.quotation.api.models.QuoteIssuanceRequest;
import com.northgate.insurance.shared.events.EventProcessingContext;

public interface QuotationServiceInterface {
    QuoteInformation getQuoteForIssuance(UUID quoteId);

    void markAsIssued(
            QuoteIssuanceRequest request,
            EventProcessingContext context);
}
