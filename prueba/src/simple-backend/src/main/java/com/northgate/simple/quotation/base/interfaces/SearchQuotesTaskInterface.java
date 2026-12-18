package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.response.QuoteResponse;
import com.northgate.simple.quotation.common.model.QuoteFilter;
import com.northgate.simple.shared.model.PageResult;

/** Contract of SearchQuotesTask. */
public interface SearchQuotesTaskInterface {

    PageResult<QuoteResponse> execute(QuoteFilter filter, int page, int size);
}
