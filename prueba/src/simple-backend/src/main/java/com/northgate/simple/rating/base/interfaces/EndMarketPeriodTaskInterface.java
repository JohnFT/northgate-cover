package com.northgate.simple.rating.base.interfaces;

import java.time.Instant;
import java.util.UUID;

import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;

public interface EndMarketPeriodTaskInterface {
    MarketsOverviewResponse.Period execute(UUID periodId, Instant endAt, UUID actor);
}
