package com.northgate.insurance.quotation.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.quotation.internal.domain.aggregates.Quote;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteId;


public interface QuoteRepositoryInterface {

    Optional<Quote> findById(QuoteId id);

    boolean existById(QuoteId id);

    void save(Quote quote );
    
    
}
