import type { Caller } from '../../shared/caller';
import type {
  CreateMarketVersionRequest,
  EndMarketPeriodRequest,
  MarketPeriod,
  MarketVersion,
  MarketsOverview,
  ScheduleMarketPeriodRequest,
} from '@shared/contracts/market.contract';
import type { MarketsRepository } from '../repositories/markets.repository';

/** Administration of market versions and periods; one backend call each. */
export class MarketsService {
  constructor(private readonly markets: MarketsRepository) {}

  overview(caller: Caller): Promise<MarketsOverview> {
    return this.markets.overview(caller);
  }

  createVersion(caller: Caller, request: CreateMarketVersionRequest): Promise<MarketVersion> {
    return this.markets.createVersion(caller, request);
  }

  schedule(caller: Caller, request: ScheduleMarketPeriodRequest): Promise<MarketPeriod> {
    return this.markets.schedule(caller, request);
  }

  end(caller: Caller, id: string, request: EndMarketPeriodRequest): Promise<MarketPeriod> {
    return this.markets.end(caller, id, request);
  }

  cancel(caller: Caller, id: string): Promise<void> {
    return this.markets.cancel(caller, id);
  }
}
