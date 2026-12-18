package com.northgate.simple.rating.base.task;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.rating.base.interfaces.CancelMarketPeriodTaskInterface;
import com.northgate.simple.rating.common.repository.MarketPeriodRepository;
import com.northgate.simple.rating.common.service.MarketPeriodService;
import com.northgate.simple.rating.common.service.MarketPeriodService.Status;
import com.northgate.simple.shared.exception.ApiException;

/** Removes a period that has not started yet. */
@Component
public class CancelMarketPeriodTask implements CancelMarketPeriodTaskInterface {

    private final MarketPeriodRepository periods;
    private final Clock clock;

    public CancelMarketPeriodTask(MarketPeriodRepository periods, Clock clock) {
        this.periods = periods;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void execute(UUID periodId) {
        var period = periods.findById(periodId)
                .orElseThrow(() -> ApiException.notFound("MARKET_ACTIVATION_NOT_FOUND", "Market activation not found"));
        periods.lockCurrency(period.currency());
        if (MarketPeriodService.status(period, clock.instant()) != Status.SCHEDULED) {
            throw ApiException.conflict("MARKET_ACTIVATION_NOT_CHANGEABLE",
                    "Only a period that has not started can be cancelled");
        }
        periods.delete(period);
        periods.flush();
    }
}
