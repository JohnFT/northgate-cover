package com.northgate.simple.rating.base.task;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.rating.base.dto.request.ScheduleMarketPeriodRequest;
import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.base.interfaces.ScheduleMarketPeriodTaskInterface;
import com.northgate.simple.rating.base.marshaller.MarketAdminMarshaller;
import com.northgate.simple.rating.common.entity.MarketPeriod;
import com.northgate.simple.rating.common.entity.MarketVersion;
import com.northgate.simple.rating.common.repository.MarketPeriodRepository;
import com.northgate.simple.rating.common.repository.MarketVersionRepository;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.MarketPeriodService;
import com.northgate.simple.shared.exception.ApiException;

/**
 * Puts a version in force for a period. One version per currency at a time; with
 * replace, periods that started earlier and overlap end at the new start.
 */
@Component
public class ScheduleMarketPeriodTask implements ScheduleMarketPeriodTaskInterface {

    private final MarketVersionRepository versions;
    private final MarketPeriodRepository periods;
    private final MarketCatalog catalog;
    private final Clock clock;

    public ScheduleMarketPeriodTask(MarketVersionRepository versions, MarketPeriodRepository periods,
            MarketCatalog catalog, Clock clock) {
        this.versions = versions;
        this.periods = periods;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Override
    @Transactional
    public MarketsOverviewResponse.Period execute(ScheduleMarketPeriodRequest request, UUID actor) {
        var stored = versions.findById(new MarketVersion.Key(request.marketId(), request.version()))
                .orElseThrow(() -> ApiException.notFound("MARKET_VERSION_NOT_FOUND",
                        "Market configuration not found: " + request.marketId() + " v" + request.version()));
        var currency = catalog.toMarket(stored).currency();
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var from = MarketPeriodService.notInThePast(
                request.validFrom() == null ? now : request.validFrom().truncatedTo(ChronoUnit.MICROS), now,
                "validFrom");
        var to = request.validTo() == null ? null : request.validTo().truncatedTo(ChronoUnit.MICROS);
        if (to != null && !to.isAfter(from)) {
            throw ApiException.invalid("INVALID_MARKET_ACTIVATION", "validTo must be after validFrom");
        }
        boolean replace = Boolean.TRUE.equals(request.replace());
        periods.lockCurrency(currency);
        var overlapping = periods.findOverlapping(currency, from, to);
        var blocking = overlapping.stream().filter(p -> !replace || !p.validFrom().isBefore(from)).toList();
        if (!blocking.isEmpty()) {
            throw new ApiException(409, "MARKET_ACTIVATION_OVERLAP",
                    "Another version of " + currency + " is in force in that period",
                    Map.of("activationIds", blocking.stream().map(p -> p.id().toString()).toList()));
        }
        overlapping.forEach(p -> p.endAt(from, actor, now));
        periods.flush();
        var period = periods.saveAndFlush(new MarketPeriod(UUID.randomUUID(), stored.marketId(), stored.version(),
                currency, from, to, actor, now));
        return MarketAdminMarshaller.toPeriod(period, now);
    }
}
