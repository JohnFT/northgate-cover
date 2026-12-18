package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.QuoteResponse;
import java.util.UUID;

/** Contract of GetQuoteTask. */
public interface GetQuoteTaskInterface {

    QuoteResponse execute(UUID quoteId);
}
