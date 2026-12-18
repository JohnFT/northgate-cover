package com.northgate.simple.bean.response;

import java.math.BigDecimal;

public record MoneyResponse(BigDecimal amount, String currency) {
}
