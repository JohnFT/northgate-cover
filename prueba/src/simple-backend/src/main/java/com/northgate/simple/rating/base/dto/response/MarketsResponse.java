package com.northgate.simple.rating.base.dto.response;

import java.util.List;

public record MarketsResponse(String defaultCurrency, List<MarketResponse> markets) {
}
