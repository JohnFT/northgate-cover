/**
 * Contracts between the Angular app and the BFF (/api/markets/*): market
 * configurations (rating parameters per currency) for administrators. Versions
 * are immutable; a period puts one version in force for its currency.
 */

import type { BusinessType } from './common.contract';

export const MARKET_PERIOD_STATUSES = ['SCHEDULED', 'ACTIVE', 'ENDED'] as const;
export type MarketPeriodStatus = (typeof MARKET_PERIOD_STATUSES)[number];

/** Rating values of a version (what a new version is created with). */
export interface MarketValues {
  readonly minimumInsuredValue: number;
  readonly maximumInsuredValue: number;
  readonly minimumPremium: number;
  readonly riskLoadingThreshold: number;
  /** 1 to 5 (1.10 = +10 %). */
  readonly riskLoadingFactor: number;
  readonly manualReviewThreshold: number;
  /** Per mille of the insured value. */
  readonly rates: Record<BusinessType, number>;
}

export interface MarketVersion extends MarketValues {
  readonly marketId: string;
  readonly version: number;
  readonly currency: string;
  readonly createdAt: string;
  /** Null for the initial versions. */
  readonly createdBy: string | null;
}

export interface MarketPeriod {
  readonly activationId: string;
  readonly marketId: string;
  readonly version: number;
  readonly currency: string;
  readonly validFrom: string;
  /** Null = open-ended. */
  readonly validTo: string | null;
  readonly status: MarketPeriodStatus;
  readonly createdAt: string;
  readonly createdBy: string | null;
  readonly endedAt: string | null;
  readonly endedBy: string | null;
}

/** Response of GET /api/markets. */
export interface MarketsOverview {
  /** The backend's clock, which decides the statuses. */
  readonly now: string;
  readonly versions: readonly MarketVersion[];
  readonly periods: readonly MarketPeriod[];
}

/** Body of POST /api/markets/versions: creates the next version of the market. */
export interface CreateMarketVersionRequest extends MarketValues {
  readonly marketId: string;
  readonly currency: string;
}

/** Body of POST /api/markets/periods. */
export interface ScheduleMarketPeriodRequest {
  readonly marketId: string;
  readonly version: number;
  /** Absent = now. */
  readonly validFrom?: string;
  /** Absent = open-ended. */
  readonly validTo?: string;
  /** End the periods of the currency that started earlier at validFrom. */
  readonly replace?: boolean;
}

/** Body of POST /api/markets/periods/:id/end. */
export interface EndMarketPeriodRequest {
  /** Absent = now. */
  readonly endAt?: string;
}
