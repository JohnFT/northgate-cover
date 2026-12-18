package com.northgate.simple.rating.base.dto.request;

import java.time.Instant;

/** endAt null = now. */
public record EndMarketPeriodRequest(Instant endAt) {
}
