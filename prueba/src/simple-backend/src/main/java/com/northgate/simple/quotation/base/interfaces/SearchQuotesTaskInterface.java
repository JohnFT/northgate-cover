package com.northgate.simple.quotation.base.interfaces;

import com.northgate.simple.quotation.base.dto.response.QuoteViewResponse;
import com.northgate.simple.quotation.common.model.QuoteFilter;
import com.northgate.simple.shared.model.PageResult;

public interface SearchQuotesTaskInterface {

    PageResult<QuoteViewResponse> execute(QuoteFilter filter, int page, int size);
}
