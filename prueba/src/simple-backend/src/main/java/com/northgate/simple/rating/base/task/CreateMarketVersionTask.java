package com.northgate.simple.rating.base.task;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.rating.base.dto.request.CreateMarketVersionRequest;
import com.northgate.simple.rating.base.dto.response.MarketsOverviewResponse;
import com.northgate.simple.rating.base.interfaces.CreateMarketVersionTaskInterface;
import com.northgate.simple.rating.base.mapper.MarketVersionMapper;
import com.northgate.simple.rating.base.marshaller.MarketAdminMarshaller;
import com.northgate.simple.rating.common.entity.MarketVersion;
import com.northgate.simple.rating.common.repository.MarketVersionRepository;
import com.northgate.simple.rating.common.service.MarketCatalog;
import com.northgate.simple.rating.common.service.MarketPeriodService;
import com.northgate.simple.shared.exception.ApiException;

/** Registers the next version of a market (immutable; not in force until a period is scheduled). */
@Component
public class CreateMarketVersionTask implements CreateMarketVersionTaskInterface {

    private final MarketVersionRepository versions;
    private final MarketCatalog catalog;
    private final Clock clock;

    public CreateMarketVersionTask(MarketVersionRepository versions, MarketCatalog catalog, Clock clock) {
        this.versions = versions;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Override
    @Transactional
    public MarketsOverviewResponse.Version execute(CreateMarketVersionRequest request, UUID actor) {
        int latest = versions.latestVersion(request.marketId());
        var market = MarketVersionMapper.toMarket(request, latest + 1);
        MarketPeriodService.validate(market);
        if (latest > 0 && !catalog.byId(request.marketId(), latest).currency().equals(market.currency())) {
            throw ApiException.invalid("INVALID_MARKET_CONFIGURATION",
                    "A market keeps its currency: " + request.marketId() + " is in "
                            + catalog.byId(request.marketId(), latest).currency());
        }
        var stored = versions.save(new MarketVersion(market.id(), market.version(), catalog.toJson(market),
                clock.instant().truncatedTo(ChronoUnit.MICROS), actor));
        return MarketAdminMarshaller.toVersion(stored, market);
    }
}
