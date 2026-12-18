package com.northgate.simple.rating.base.interfaces;

import java.util.UUID;

import com.northgate.simple.rating.base.dto.request.ScheduleMarketPeriodRequest;
import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;

public interface ScheduleMarketPeriodTaskInterface {
    MarketsOverviewResponse.Period execute(ScheduleMarketPeriodRequest request, UUID actor);
}
