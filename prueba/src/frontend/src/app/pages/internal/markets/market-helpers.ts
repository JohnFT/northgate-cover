import { HttpErrorResponse } from '@angular/common/http';

import type { PageTexts } from '@shared/contracts/content.contract';
import type {
  MarketPeriod,
  MarketsOverview,
  MarketVersion,
} from '@shared/contracts/market.contract';

type Texts = PageTexts<'markets'>;
type Failure = keyof Texts['errors'];
/** One currency: its versions (newest first), the version in force and every period. */
export interface CurrencyMarkets {
  readonly currency: string;
  readonly marketId: string;
  readonly versions: readonly MarketVersion[];
  readonly periods: readonly MarketPeriod[];
  readonly active: MarketPeriod | null;
  readonly activeVersion: MarketVersion | null;
  readonly scheduled: readonly MarketPeriod[];
}
/** Versions and periods by currency; the default ordering is by currency code. */
export function groupByCurrency(overview: MarketsOverview | undefined): CurrencyMarkets[] {
  if (!overview) return [];
  const currencies = [...new Set(overview.versions.map((v) => v.currency))].sort();
  return currencies.map((currency) => {
    const versions = overview.versions
      .filter((v) => v.currency === currency)
      .sort((a, b) => a.marketId.localeCompare(b.marketId) || b.version - a.version);
    const periods = overview.periods
      .filter((p) => p.currency === currency)
      .sort((a, b) => b.validFrom.localeCompare(a.validFrom));
    const active = periods.find((p) => p.status === 'ACTIVE') ?? null;
    const activeVersion = active
      ? (versions.find((v) => v.marketId === active.marketId && v.version === active.version) ??
        null)
      : null;
    return {
      currency,
      marketId: activeVersion?.marketId ?? versions[0].marketId,
      versions,
      periods,
      active,
      activeVersion,
      scheduled: periods.filter((p) => p.status === 'SCHEDULED').reverse(),
    };
  });
}

/** "1,10" or "1.10" → 1.1; null when it is not a number. */
export function decimal(text: string): number | null {
  const value = Number(text.trim().replace(',', '.'));
  return text.trim() !== '' && Number.isFinite(value) ? value : null;
}

/** A datetime-local value (2026-12-24T09:00), read as UTC; undefined when empty. */
export function utc(value: string): string | undefined {
  if (!value) return undefined;
  const date = new Date(value.length === 16 ? `${value}:00Z` : `${value}Z`);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

export function failureOf(error: unknown): { key: Failure; detail: string } {
  if (!(error instanceof HttpErrorResponse)) return { key: 'unconfirmed', detail: '' };
  const body = (error.error ?? {}) as { code?: string; detail?: string };
  const detail = body.detail ?? '';
  if (body.code === 'MARKET_ACTIVATION_OVERLAP') return { key: 'overlap', detail };
  if (body.code === 'MARKET_ACTIVATION_NOT_CHANGEABLE') return { key: 'notChangeable', detail };
  if (error.status === 404) return { key: 'notFound', detail };
  if (error.status === 403) return { key: 'permissions', detail };
  if (error.status === 400) return { key: 'invalid', detail };
  return { key: 'unconfirmed', detail };
}
