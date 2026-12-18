package com.northgate.simple.rating.base.task;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.base.interfaces.GetMarketsOverviewTaskInterface;
import com.northgate.simple.rating.base.marshaller.MarketAdminMarshaller;
import com.northgate.simple.rating.common.repository.MarketPeriodRepository;
import com.northgate.simple.rating.common.repository.MarketVersionRepository;
import com.northgate.simple.rating.common.service.MarketCatalog;

/** Every market version and every period, for the administrators. */
@Component
public class GetMarketsOverviewTask implements GetMarketsOverviewTaskInterface {

    private final MarketVersionRepository versions;
    private final MarketPeriodRepository periods;
    private final MarketCatalog catalog;
    private final Clock clock;

    public GetMarketsOverviewTask(MarketVersionRepository versions, MarketPeriodRepository periods,
            MarketCatalog catalog, Clock clock) {
        this.versions = versions;
        this.periods = periods;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public MarketsOverviewResponse execute() {
        var all = versions.findAllByOrderByMarketIdAscVersionAsc().stream()
                .map(v -> MarketAdminMarshaller.toVersion(v, catalog.toMarket(v))).toList();
        return MarketAdminMarshaller.toOverview(clock.instant(), all, periods.findAllByOrderByCurrencyAscValidFromAsc());
    }
}
