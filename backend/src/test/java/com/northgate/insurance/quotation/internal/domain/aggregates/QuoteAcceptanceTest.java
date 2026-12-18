package com.northgate.insurance.quotation.internal.domain.aggregates;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.quotation.internal.domain.valueobject.QuoteValidity;
import com.northgate.insurance.rating.api.models.*;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.*;
import com.northgate.insurance.user.api.models.UserId;

class QuoteAcceptanceTest {
    private final LocalDate today = LocalDate.parse("2026-03-01");
    private final Instant now = Instant.parse("2026-03-01T12:00:00Z");

    private Quote quote(int amount, int version, int threshold) {
        var eur = Currency.getInstance("EUR");
        var market = new MarketConfiguration(new MarketConfigurationId("TEST_EUR", version), version,
                eur, BigDecimal.valueOf(10000), BigDecimal.valueOf(2000000), BigDecimal.valueOf(100),
                BigDecimal.valueOf(500000), new BigDecimal("1.10"), BigDecimal.valueOf(threshold),
                Map.of(BusinessType.OFFICE, new BigDecimal("1.2")));
        return Quote.create(new BusinessInformation("Office", BusinessType.OFFICE),
                InsuredValue.of(BigDecimal.valueOf(amount), eur), new Money(BigDecimal.valueOf(660), eur),
                today.plusDays(40), QuoteValidity.create(now), market, today, now, UserId.generate(), "New");
    }

    @Test
    void expiredQuoteCannotIssue() {
        var quote = quote(500000, 1, 500000);
        assertEquals(ErrorCode.QUOTE_EXPIRED, assertThrows(BusinessException.class,
                () -> quote.validateIssuance(now.plusSeconds(31 * 86400), today.plusDays(31))).getCode());
    }

    @Test
    void thresholdIsExclusiveAndVersioned() {
        assertEquals(ReviewStatus.NOT_REQUIRED, quote(500000, 1, 500000).getReviewStatus());
        var original = quote(500001, 1, 500000);
        assertEquals(ReviewStatus.PENDING, original.getReviewStatus());
        assertEquals(ReviewStatus.NOT_REQUIRED, quote(500001, 2, 550000).getReviewStatus());
        assertEquals(ReviewStatus.PENDING, original.getReviewStatus());
    }

    @Test
    void rejectedQuoteCannotIssue() {
        var quote = quote(500001, 1, 500000);
        quote.reject(now, UserId.generate(), "Risk");
        assertEquals(ErrorCode.QUOTE_REJECTED, assertThrows(BusinessException.class,
                () -> quote.validateIssuance(now, today)).getCode());
        assertNull(quote.getPolicyId());
    }
}
