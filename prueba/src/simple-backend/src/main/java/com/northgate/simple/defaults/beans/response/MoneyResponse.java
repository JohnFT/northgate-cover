package com.northgate.simple.defaults.beans.response;

import java.math.BigDecimal;

public record MoneyResponse(BigDecimal amount, String currency) {
}
