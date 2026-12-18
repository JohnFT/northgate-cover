package com.northgate.simple.rating.base.interfaces;

import com.northgate.simple.rating.base.dto.response.MarketsResponse;

/** Markets that rate new quotes (the latest version per currency) and the default currency. */
public interface ListMarketsTaskInterface {

    MarketsResponse execute();
}
