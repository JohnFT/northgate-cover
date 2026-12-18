package com.northgate.simple.rating.base.interfaces;

import java.util.UUID;

import com.northgate.simple.rating.base.dto.request.CreateMarketVersionRequest;
import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;

public interface CreateMarketVersionTaskInterface {
    MarketsOverviewResponse.Version execute(CreateMarketVersionRequest request, UUID actor);
}
