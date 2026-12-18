import { isPlatformBrowser } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  PLATFORM_ID,
  computed,
  inject,
  signal,
  type WritableSignal,
} from '@angular/core';
import { injectMutation, injectQuery, QueryClient } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import type { PageTexts } from '@shared/contracts/content.contract';
import type {
  CreateMarketVersionRequest,
  MarketPeriod,
  MarketsOverview,
  MarketVersion,
  ScheduleMarketPeriodRequest,
} from '@shared/contracts/market.contract';
import { DayPipe, FillPipe, MoneyPipe } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';

type Texts = PageTexts<'markets'>;
type Failure = keyof Texts['errors'];
type Done = keyof Texts['done'];

const VALUE_FIELDS = [
  'minimumInsuredValue',
  'maximumInsuredValue',
  'minimumPremium',
  'riskLoadingThreshold',
  'manualReviewThreshold',
] as const;
type ValueField = (typeof VALUE_FIELDS)[number];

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

/** What the side panel shows. */
type Panel =
  | { readonly kind: 'version'; readonly base: MarketVersion | null }
  | { readonly kind: 'enable'; readonly version: MarketVersion }
  | { readonly kind: 'end'; readonly period: MarketPeriod };

const OVERVIEW_KEY = ['markets'] as const;

/**
 * Administration of markets: versions are immutable (a change is the next
 * version) and a period puts one version in force for its currency. Dates are
 * entered and shown in UTC, like the rest of the workspace.
 */
@Component({
  selector: 'app-markets',
  imports: [DayPipe, FillPipe, MoneyPipe],
  templateUrl: './markets.html',
})
export class Markets {
  private readonly http = inject(HttpClient);
  private readonly queries = inject(QueryClient);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  protected readonly content = injectPageContent('markets', (t) => t.title);
  protected readonly businessTypes = BUSINESS_TYPES;
  protected readonly valueFields = VALUE_FIELDS;

  protected readonly overview = injectQuery(() => ({
    queryKey: OVERVIEW_KEY,
    queryFn: () => firstValueFrom(this.http.get<MarketsOverview>('/api/markets')),
    // Business data for administrators only: read in the browser, never in the server render
    enabled: this.browser,
  }));

  protected readonly currencies = computed(() => groupByCurrency(this.overview.data()));

  protected readonly panel = signal<Panel | null>(null);
  protected readonly failure = signal<{ key: Failure; detail: string } | null>(null);
  protected readonly done = signal<{ key: Done; params: Record<string, string | number> } | null>(
    null,
  );

  // Version form: text as typed (decimal comma accepted), parsed on submit
  protected readonly versionForm = {
    marketId: signal(''),
    currency: signal(''),
    minimumInsuredValue: signal(''),
    maximumInsuredValue: signal(''),
    minimumPremium: signal(''),
    riskLoadingThreshold: signal(''),
    riskLoadingFactor: signal(''),
    manualReviewThreshold: signal(''),
    rates: Object.fromEntries(BUSINESS_TYPES.map((type) => [type, signal('')])) as Record<
      BusinessType,
      WritableSignal<string>
    >,
  };
  // Period forms: datetime-local values, read as UTC
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly replace = signal(true);
  protected readonly endAt = signal('');

  protected readonly createVersion = injectMutation(() => ({
    mutationFn: (request: CreateMarketVersionRequest) =>
      firstValueFrom(this.http.post<MarketVersion>('/api/markets/versions', request)),
    onSuccess: (version: MarketVersion) =>
      this.succeed('created', { market: version.marketId, version: version.version }),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  protected readonly schedule = injectMutation(() => ({
    mutationFn: (request: ScheduleMarketPeriodRequest) =>
      firstValueFrom(this.http.post<MarketPeriod>('/api/markets/periods', request)),
    onSuccess: (period: MarketPeriod) =>
      this.succeed('enabled', {
        market: period.marketId,
        version: period.version,
        from: period.validFrom,
      }),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  protected readonly end = injectMutation(() => ({
    mutationFn: ({ id, endAt }: { id: string; endAt?: string }) =>
      firstValueFrom(
        this.http.post<MarketPeriod>(`/api/markets/periods/${id}/end`, endAt ? { endAt } : {}),
      ),
    onSuccess: () => this.succeed('ended', {}),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  protected readonly cancel = injectMutation(() => ({
    mutationFn: (id: string) =>
      firstValueFrom(this.http.delete<void>(`/api/markets/periods/${id}`)),
    onSuccess: () => this.succeed('cancelled', {}),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  protected readonly busy = computed(
    () =>
      this.createVersion.isPending() ||
      this.schedule.isPending() ||
      this.end.isPending() ||
      this.cancel.isPending(),
  );

  /** Opens the version form, copying the values of {@code base} (empty for a new market). */
  protected openVersion(base: MarketVersion | null) {
    const f = this.versionForm;
    f.marketId.set(base?.marketId ?? '');
    f.currency.set(base?.currency ?? '');
    for (const field of VALUE_FIELDS) f[field].set(base ? String(base[field]) : '');
    f.riskLoadingFactor.set(base ? String(base.riskLoadingFactor) : '1.10');
    for (const type of BUSINESS_TYPES) f.rates[type].set(base ? String(base.rates[type]) : '');
    this.open({ kind: 'version', base });
  }

  protected openEnable(version: MarketVersion) {
    this.from.set('');
    this.to.set('');
    this.replace.set(true);
    this.open({ kind: 'enable', version });
  }

  protected openEnd(period: MarketPeriod) {
    this.endAt.set('');
    this.open({ kind: 'end', period });
  }

  protected close() {
    this.panel.set(null);
    this.failure.set(null);
  }

  protected cancelPeriod(period: MarketPeriod, question: string) {
    if (this.busy() || !confirm(question)) return;
    this.failure.set(null);
    this.done.set(null);
    this.cancel.mutate(period.activationId);
  }

  protected text(target: WritableSignal<string>, event: Event) {
    target.set((event.target as HTMLInputElement).value);
  }

  protected submit(event: Event) {
    event.preventDefault();
    const panel = this.panel();
    if (!panel || this.busy()) return;
    this.failure.set(null);
    if (panel.kind === 'version') {
      const request = this.versionRequest();
      if (request === 'required') this.failure.set({ key: 'required', detail: '' });
      else if (typeof request === 'string') this.failure.set({ key: 'invalid', detail: request });
      else this.createVersion.mutate(request);
    } else if (panel.kind === 'enable') {
      const validFrom = utc(this.from());
      const validTo = utc(this.to());
      this.schedule.mutate({
        marketId: panel.version.marketId,
        version: panel.version.version,
        ...(validFrom ? { validFrom } : {}),
        ...(validTo ? { validTo } : {}),
        replace: this.replace(),
      });
    } else {
      const endAt = utc(this.endAt());
      this.end.mutate({ id: panel.period.activationId, ...(endAt ? { endAt } : {}) });
    }
  }

  /** The request, 'required' when something is missing, or the name of an invalid field. */
  private versionRequest(): CreateMarketVersionRequest | string {
    const f = this.versionForm;
    const marketId = f.marketId().trim().toUpperCase();
    const currency = f.currency().trim().toUpperCase();
    const texts = [
      marketId,
      currency,
      f.riskLoadingFactor(),
      ...VALUE_FIELDS.map((field) => f[field]()),
      ...BUSINESS_TYPES.map((type) => f.rates[type]()),
    ];
    if (texts.some((value) => value.trim() === '')) return 'required';
    const values = {} as Record<ValueField | 'riskLoadingFactor', number>;
    for (const field of [...VALUE_FIELDS, 'riskLoadingFactor'] as const) {
      const value = decimal(f[field]());
      if (value === null || value <= 0) return field;
      values[field] = value;
    }
    const rates = {} as Record<BusinessType, number>;
    for (const type of BUSINESS_TYPES) {
      const value = decimal(f.rates[type]());
      if (value === null || value <= 0) return type;
      rates[type] = value;
    }
    return { marketId, currency, ...values, rates };
  }

  private open(panel: Panel) {
    this.failure.set(null);
    this.done.set(null);
    this.panel.set(panel);
  }

  private succeed(key: Done, params: Record<string, string | number>) {
    this.panel.set(null);
    this.done.set({ key, params });
    void this.queries.invalidateQueries({ queryKey: OVERVIEW_KEY });
  }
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
function decimal(text: string): number | null {
  const value = Number(text.trim().replace(',', '.'));
  return text.trim() !== '' && Number.isFinite(value) ? value : null;
}

/** A datetime-local value (2026-12-24T09:00), read as UTC; undefined when empty. */
function utc(value: string): string | undefined {
  if (!value) return undefined;
  const date = new Date(value.length === 16 ? `${value}:00Z` : `${value}Z`);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

function failureOf(error: unknown): { key: Failure; detail: string } {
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
