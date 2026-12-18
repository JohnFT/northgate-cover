import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  computed,
  inject,
  Injectable,
  PLATFORM_ID,
  signal,
  type WritableSignal,
} from '@angular/core';
import { injectMutation, injectQuery, QueryClient } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { PageTexts } from '@shared/contracts/content.contract';
import type {
  CreateMarketVersionRequest,
  MarketPeriod,
  MarketsOverview,
  MarketVersion,
} from '@shared/contracts/market.contract';

import { injectPageContent } from '../../../core/content/page-content';

import { failureOf, groupByCurrency, utc } from './market-helpers';
import { injectMarketPeriods } from './market-periods';
import { VersionEditor } from './version-editor';
export { groupByCurrency, type CurrencyMarkets } from './market-helpers';
type Texts = PageTexts<'markets'>;
type Failure = keyof Texts['errors'];
type Done = keyof Texts['done'];
/** What the side panel shows. */
export type Panel =
  | { readonly kind: 'version'; readonly base: MarketVersion | null }
  | { readonly kind: 'enable'; readonly version: MarketVersion }
  | { readonly kind: 'end'; readonly period: MarketPeriod };

const OVERVIEW_KEY = ['markets'] as const;

/**
 * Administration of markets: versions are immutable (a change is the next
 * version) and a period puts one version in force for its currency. Dates are
 * entered and shown in UTC, like the rest of the workspace.
 */
@Injectable()
export class MarketsStore extends VersionEditor {
  private readonly http = inject(HttpClient);
  private readonly queries = inject(QueryClient);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  readonly content = injectPageContent('markets', (t) => t.title);
  readonly overview = injectQuery(() => ({
    queryKey: OVERVIEW_KEY,
    queryFn: () => firstValueFrom(this.http.get<MarketsOverview>('/api/markets')),
    // Business data for administrators only: read in the browser, never in the server render
    enabled: this.browser,
  }));

  readonly currencies = computed(() => groupByCurrency(this.overview.data()));

  readonly panel = signal<Panel | null>(null);
  readonly failure = signal<{ key: Failure; detail: string } | null>(null);
  readonly done = signal<{ key: Done; params: Record<string, string | number> } | null>(null);

  // Period forms: datetime-local values, read as UTC
  readonly from = signal('');
  readonly to = signal('');
  readonly replace = signal(true);
  readonly endAt = signal('');

  readonly createVersion = injectMutation(() => ({
    mutationFn: (request: CreateMarketVersionRequest) =>
      firstValueFrom(this.http.post<MarketVersion>('/api/markets/versions', request)),
    onSuccess: (version: MarketVersion) =>
      this.succeed('created', { market: version.marketId, version: version.version }),
    onError: (error: unknown) => this.failure.set(failureOf(error)),
  }));

  private readonly periods = injectMarketPeriods(
    (key, params) => this.succeed(key, params),
    this.failure,
  );
  readonly schedule = this.periods.schedule;
  readonly end = this.periods.end;
  readonly cancel = this.periods.cancel;
  readonly busy = computed(
    () =>
      this.createVersion.isPending() ||
      this.schedule.isPending() ||
      this.end.isPending() ||
      this.cancel.isPending(),
  );

  /** Opens the version form, copying the values of {@code base} (empty for a new market). */
  openVersion(base: MarketVersion | null) {
    this.fillVersion(base);
    this.open({ kind: 'version', base });
  }

  openEnable(version: MarketVersion) {
    this.from.set('');
    this.to.set('');
    this.replace.set(true);
    this.open({ kind: 'enable', version });
  }

  openEnd(period: MarketPeriod) {
    this.endAt.set('');
    this.open({ kind: 'end', period });
  }

  close() {
    this.panel.set(null);
    this.failure.set(null);
  }

  cancelPeriod(period: MarketPeriod, question: string) {
    if (this.busy() || !confirm(question)) return;
    this.failure.set(null);
    this.done.set(null);
    this.cancel.mutate(period.activationId);
  }

  text(target: WritableSignal<string>, event: Event) {
    target.set((event.target as HTMLInputElement).value);
  }

  submit(event: Event) {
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
