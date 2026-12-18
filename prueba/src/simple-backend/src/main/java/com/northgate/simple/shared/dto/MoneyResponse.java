package com.northgate.simple.shared.dto;

import java.math.BigDecimal;

public record MoneyResponse(BigDecimal amount, String currency) {
}
