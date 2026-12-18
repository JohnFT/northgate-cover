package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.QuoteResponse;
import com.northgate.simple.defaults.models.PageResult;
import com.northgate.simple.defaults.models.QuoteFilter;

/** Contract of SearchQuotesTask. */
public interface SearchQuotesTaskInterface {

    PageResult<QuoteResponse> execute(QuoteFilter filter, int page, int size);
}
