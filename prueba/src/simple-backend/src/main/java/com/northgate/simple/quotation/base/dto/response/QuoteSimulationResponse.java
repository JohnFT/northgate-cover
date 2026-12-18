package com.northgate.simple.quotation.base.dto.response;

import com.northgate.simple.rating.common.model.PremiumBreakdown;

public record QuoteSimulationResponse(String marketId, int marketVersion, String currency, PremiumBreakdown premium) {
}
