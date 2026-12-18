package com.northgate.simple.rating.base.task;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.base.interfaces.EndMarketPeriodTaskInterface;
import com.northgate.simple.rating.base.marshaller.MarketAdminMarshaller;
import com.northgate.simple.rating.common.repository.MarketPeriodRepository;
import com.northgate.simple.rating.common.service.MarketPeriodService;
import com.northgate.simple.rating.common.service.MarketPeriodService.Status;
import com.northgate.simple.shared.exception.ApiException;

/** Ends a period early: only shortened, never into the past. */
@Component
public class EndMarketPeriodTask implements EndMarketPeriodTaskInterface {

    private final MarketPeriodRepository periods;
    private final Clock clock;

    public EndMarketPeriodTask(MarketPeriodRepository periods, Clock clock) {
        this.periods = periods;
        this.clock = clock;
    }

    @Override
    @Transactional
    public MarketsOverviewResponse.Period execute(UUID periodId, Instant endAt, UUID actor) {
        var period = periods.findById(periodId)
                .orElseThrow(() -> ApiException.notFound("MARKET_ACTIVATION_NOT_FOUND", "Market activation not found"));
        periods.lockCurrency(period.currency());
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (MarketPeriodService.status(period, now) == Status.ENDED) {
            throw ApiException.conflict("MARKET_ACTIVATION_NOT_CHANGEABLE", "The period has already ended");
        }
        var end = MarketPeriodService.notInThePast(endAt == null ? now : endAt.truncatedTo(ChronoUnit.MICROS), now,
                "endAt");
        if (!end.isAfter(period.validFrom())) {
            throw ApiException.invalid("INVALID_MARKET_ACTIVATION", "The period has not started yet: cancel it instead");
        }
        if (period.validTo() != null && !end.isBefore(period.validTo())) {
            throw ApiException.invalid("INVALID_MARKET_ACTIVATION", "A period can only be shortened");
        }
        period.endAt(end, actor, now);
        periods.flush();
        return MarketAdminMarshaller.toPeriod(period, now);
    }
}
