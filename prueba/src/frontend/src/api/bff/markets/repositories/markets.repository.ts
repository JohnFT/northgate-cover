import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import type { components } from '../../core/backend-api';
import type { HttpClient } from '../../core/http-client';
import type { Caller } from '../../shared/caller';
import type {
  CreateMarketVersionRequest,
  EndMarketPeriodRequest,
  MarketPeriod,
  MarketVersion,
  MarketsOverview,
  ScheduleMarketPeriodRequest,
} from '@shared/contracts/market.contract';

/**
 * The backend's /api/markets (Bearer token). No Idempotency-Key: a repeated
 * period answers 409 (overlap) and a repeated version only adds a version that
 * is not in force. Backend 4xx Problem Details reach the browser unchanged.
 */
export class MarketsRepository {
  constructor(private readonly backend: HttpClient) {}

  async overview(caller: Caller): Promise<MarketsOverview> {
    const dto = await this.backend.get<OverviewDto>(caller, '/api/markets');
    return {
      now: dto.now,
      versions: dto.versions.map(MarketsMapper.toVersion),
      periods: dto.periods.map(MarketsMapper.toPeriod),
    };
  }

  async createVersion(caller: Caller, request: CreateMarketVersionRequest): Promise<MarketVersion> {
    return MarketsMapper.toVersion(
      await this.backend.post<VersionDto>(caller, '/api/markets/versions', request),
    );
  }

  async schedule(caller: Caller, request: ScheduleMarketPeriodRequest): Promise<MarketPeriod> {
    return MarketsMapper.toPeriod(
      await this.backend.post<PeriodDto>(caller, '/api/markets/periods', request),
    );
  }

  async end(caller: Caller, id: string, request: EndMarketPeriodRequest): Promise<MarketPeriod> {
    const path = `/api/markets/periods/${encodeURIComponent(id)}/end`;
    return MarketsMapper.toPeriod(await this.backend.post<PeriodDto>(caller, path, request));
  }

  async cancel(caller: Caller, id: string): Promise<void> {
    await this.backend.delete(caller, `/api/markets/periods/${encodeURIComponent(id)}`);
  }
}

// Backend DTOs, generated from the backend's OpenAPI (npm run api:generate).
// They never reach the browser: MarketsMapper copies the documented fields only.
type Schemas = components['schemas'];
type OverviewDto = Schemas['MarketsOverview'];
type VersionDto = Schemas['MarketVersion'];
type PeriodDto = Schemas['MarketPeriod'];

/** Backend DTOs → the browser's contracts. Copies only the documented fields. */
const MarketsMapper = {
  toVersion(dto: VersionDto): MarketVersion {
    return {
      marketId: dto.marketId,
      version: dto.version,
      currency: dto.currency,
      minimumInsuredValue: dto.minimumInsuredValue,
      maximumInsuredValue: dto.maximumInsuredValue,
      minimumPremium: dto.minimumPremium,
      riskLoadingThreshold: dto.riskLoadingThreshold,
      riskLoadingFactor: dto.riskLoadingFactor,
      manualReviewThreshold: dto.manualReviewThreshold,
      rates: Object.fromEntries(
        BUSINESS_TYPES.map((type) => [type, dto.rates[type] ?? 0]),
      ) as Record<BusinessType, number>,
      createdAt: dto.createdAt,
      createdBy: dto.createdBy ?? null,
    };
  },

  toPeriod(dto: PeriodDto): MarketPeriod {
    return {
      activationId: dto.activationId,
      marketId: dto.marketId,
      version: dto.version,
      currency: dto.currency,
      validFrom: dto.validFrom,
      validTo: dto.validTo ?? null,
      status: dto.status,
      createdAt: dto.createdAt,
      createdBy: dto.createdBy ?? null,
      endedAt: dto.endedAt ?? null,
      endedBy: dto.endedBy ?? null,
    };
  },
};
