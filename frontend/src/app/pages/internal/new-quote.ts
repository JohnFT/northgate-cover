import { NgTemplateOutlet, isPlatformBrowser } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { type Subscription, Subject, EMPTY, of, timer, switchMap, catchError } from 'rxjs';
import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import {
  BUSINESS_ID_TYPES,
  normalizedBusinessId,
  type BusinessIdType,
  type QuoteMarkets,
  type CreateQuoteRequest,
  type QuoteCommandResult,
  type QuoteView,
  type QuoteSimulation,
} from '@shared/contracts/quote.contract';
import { AuthService } from '../../core/auth/auth.service';
import { fill, FORMAT_PIPES } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';
import { ProjectionTracker } from './projection-tracker';
import { initialData } from './render-data';

const blank = {
  businessName: '',
  businessIdType: 'VAT' as BusinessIdType,
  businessIdNumber: '',
  currency: 'EUR',
  businessType: null as BusinessType | null,
  insuredValue: null as number | null,
  startDate: '',
  reason: '',
};
type Field = keyof typeof blank;
const iso = (d: Date) => d.toISOString().slice(0, 10);

@Component({
  selector: 'app-new-quote',
  imports: [NgTemplateOutlet, RouterLink, ...FORMAT_PIPES],
  templateUrl: './new-quote.html',
})
export class NewQuote {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly destroy = inject(DestroyRef);
  private readonly tracker = inject(ProjectionTracker);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly keys = new Map<string, string>();
  private poll?: Subscription;
  private dirty = false;
  protected readonly content = injectPageContent('record', (t) => t.titles.create);
  protected readonly idTouched = signal(false);
  protected readonly idTypes = BUSINESS_ID_TYPES;
  protected readonly catalog = signal<QuoteMarkets>({ defaultCurrency: 'EUR', markets: [] });
  private manualId = false;
  protected readonly editIdentification = signal(false);
  protected readonly normalizedId = computed(() =>
    normalizedBusinessId(this.draft().businessIdType, this.draft().businessIdNumber),
  );
  private readonly fallbackMarket = signal<QuoteSimulation | null>(null);
  protected readonly market = computed(() => {
    const currency = this.draft().currency;
    const fallback = this.fallbackMarket();
    const m =
      this.catalog().markets.find((m) => m.currency === currency) ??
      (fallback?.currency === currency ? fallback : null);
    return {
      currency,
      known: !!m,
      months: m?.coverageMonths ?? 12,
      advanceDays: m?.startDateWindowDays ?? 60,
      min: m?.minimumInsuredValue ?? 1,
      max: m?.maximumInsuredValue ?? Number.MAX_SAFE_INTEGER,
      symbol:
        currency === 'EUR'
          ? '€'
          : currency === 'USD'
            ? 'US$'
            : currency === 'COP'
              ? 'COP $'
              : currency,
    };
  });
  protected chooseType(value: string) {
    this.manualId = true;
    this.change('businessIdType', value as BusinessIdType);
    this.errors.update((e) => ({ ...e, businessIdNumber: undefined }));
  }
  private selectMarket(currency: string) {
    const businessIdType = currency === 'COP' ? 'NIT' : currency === 'USD' ? 'EIN' : 'VAT';
    this.draft.update((d) => ({
      ...d,
      currency,
      businessIdType: this.manualId ? d.businessIdType : businessIdType,
    }));
  }
  protected changeCurrency(currency: string) {
    this.dirty = true;
    this.selectMarket(currency);
    this.editIdentification.set(!this.normalizedId());
    this.errors.set({});
    this.requests.next(null);
    this.result.set(null);
    this.budget.set(null);
    this.minimum.set(null);
    const n = this.draft().insuredValue;
    if (n !== null) {
      this.change('insuredValue', Math.max(this.limits().min, Math.min(this.limits().max, n)));
      this.prepareOptions();
      this.recalculate(400);
    }
  }
  protected readonly types = BUSINESS_TYPES;
  protected readonly icons = {
    shield: 'M12 2 4 5v7q0 6 8 10 8-4 8-10V5z',
    calendar: 'M3 5h18v16H3zM7 3v4m10-4v4M3 10h18',
    coins: 'M3 6a9 3 0 1 0 18 0 9 3 0 1 0-18 0v12a9 3 0 0 0 18 0V6M3 12a9 3 0 0 0 18 0',
    info: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M12 11v5m0-9v.3',
    check: 'M5 12l5 5L20 7',
    next: 'M4 12h16m-7-7 7 7-7 7',
    back: 'M20 12H4m7-7-7 7 7 7',
    reset: 'M20 10a8 8 0 1 0 0 5M20 4v6h-6',
    external: 'M14 3h7v7m0-7L11 13M10 5H4v15h15v-6',
    list: 'M3 6h1m4 0h13M3 12h1m4 0h13M3 18h1m4 0h13',
    plus: 'M12 4v16M4 12h16',
    OFFICE: 'M4 21V3h12v18M2 21h20M16 9h4v12M8 7h4M8 11h4M8 15h4',
    RETAIL_SHOP:
      'M3 10l2-6h14l2 6a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0M5 13v8h14v-8M10 21v-5h4v5',
    RESTAURANT: 'M4 3v6q3 5 6 0V3M7 3v18M19 21V3q-5 3-5 11h5',
    WORKSHOP: 'M14 4a6 6 0 0 0-6 8l-5 5a3 3 0 0 0 4 4l5-5a6 6 0 0 0 8-7l-4 4-5-5z',
  };
  protected readonly reviewer =
    this.auth.hasPermission('QUOTE_APPROVE') || this.auth.hasPermission('QUOTE_REJECT');
  protected readonly step = signal(1);
  protected readonly draft = signal(blank);
  protected readonly busy = signal(false);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  protected readonly saved = signal<QuoteCommandResult | null>(null);
  protected readonly quote = signal<QuoteView | null>(null);
  protected readonly failure = signal<'permissions' | 'invalid' | 'unknown' | null>(null);
  protected readonly errors = signal<Partial<Record<Field, string>>>({});
  protected readonly today: string;
  protected get latest() {
    const day = new Date(this.today);
    day.setUTCDate(day.getUTCDate() + this.market().advanceDays);
    return iso(day);
  }
  protected readonly businessValid = computed(() => {
    const { businessName, businessType } = this.draft();
    return (
      !!this.normalizedId() &&
      !!businessName.trim() &&
      businessName.trim().length <= 255 &&
      !!businessType
    );
  });
  protected readonly amountValid = computed(() => {
    const n = this.draft().insuredValue;
    return n !== null && n >= this.limits().min && n <= this.limits().max;
  });
  protected readonly dateValid = computed(() => {
    const date = this.draft().startDate;
    return date >= this.today && date <= this.latest && /^\d{4}-\d{2}-\d{2}$/.test(date);
  });
  protected readonly valid = computed(() => {
    const reason = this.draft().reason.trim();
    return (
      this.businessValid() &&
      this.amountValid() &&
      this.dateValid() &&
      !!reason &&
      reason.length <= 500
    );
  });
  private readonly source = inject(ActivatedRoute).snapshot.queryParams['from'];
  protected readonly result = signal<QuoteSimulation | null>(null);
  protected readonly limits = this.market;
  protected readonly values = signal<number[]>([]);
  protected readonly selected = signal(1);
  protected readonly letters = ['A', 'B', 'C'];
  protected readonly budget = signal<number | null>(null);
  protected readonly minimum = signal<number | null>(null);
  protected readonly simulationFailed = signal(false);
  protected readonly invalidValues = computed(() =>
    this.values().some(
      (n) => !Number.isFinite(n) || n < this.limits().min || n > this.limits().max,
    ),
  );
  private readonly requests = new Subject<number | null>();
  protected readonly suggested = computed(() => {
    const options = this.result()?.options.slice(0, 3) ?? [];
    return options.reduce(
      (best, o, i) =>
        o.insuredValue >= (this.minimum() ?? 0) &&
        o.annualPremium <= (this.budget() ?? Infinity) &&
        (best < 0 || o.insuredValue > options[best].insuredValue)
          ? i
          : best,
      -1,
    );
  });
  protected readonly chart = computed(() => {
    const result = this.result();
    if (!result) return null;
    const data = [...result.options].sort((a, b) => a.insuredValue - b.insuredValue);
    const low = Math.min(data[0].insuredValue, result.riskLoadingThreshold);
    const high = Math.max(data[data.length - 1].insuredValue, result.riskLoadingThreshold, low + 1);
    const top = Math.max(1, ...data.map((o) => o.annualPremium)) * 1.15;
    const x = (n: number) => 60 + (310 * (n - low)) / (high - low);
    const y = (n: number) => 195 - (145 * n) / top;
    const ticks = Array.from({ length: 5 }, (_, i) => ({
      x: low + ((high - low) * i) / 4,
      y: (top * i) / 4,
    }));
    return {
      data,
      x,
      y,
      ticks,
      // Stagger nearby labels, including identical options at the market limits.
      offsets: result.options.slice(0, 3).map((o, i) => {
        const close = result.options
          .slice(0, i)
          .filter((other) => Math.abs(x(other.insuredValue) - x(o.insuredValue)) < 22).length;
        return (y(o.annualPremium) < 105 ? 1 : -1) * (18 + close * 22);
      }),
      line: data.map((o) => x(o.insuredValue) + ',' + y(o.annualPremium)).join(' '),
    };
  });
  private readonly formats = computed(() =>
    [false, true].map(
      (compact) =>
        new Intl.NumberFormat(this.content()?.format.locale, {
          style: 'currency',
          currency: this.result()?.currency ?? this.market().currency,
          notation: compact ? 'compact' : 'standard',
          minimumFractionDigits: 0,
          maximumFractionDigits: compact ? 1 : 2,
        }),
    ),
  );
  protected money(n: number, compact = false) {
    return this.formats()[compact ? 1 : 0].format(n);
  }
  protected rate(factor: number) {
    return Number(((factor - 1) * 100).toFixed(4));
  }
  protected optional(n: number) {
    return Number.isFinite(n) ? n : null;
  }
  protected updateOption(i: number, n: number) {
    this.values.update((old) => old.map((v, j) => (j === i ? n : v)));
    this.recalculate(400);
  }
  protected recalculate(delay = 0) {
    this.result.set(null);
    this.simulationFailed.set(false);
    this.requests.next(this.invalidValues() ? null : delay);
  }
  private simulate() {
    const { min, max } = this.limits();
    const values = this.values();
    const start = Math.max(min, Math.floor(Math.min(...values) / 2));
    const points = this.market().known
      ? Array.from({ length: 12 }, (_, i) => Math.round(start + ((max - start) * i) / 11))
      : [];
    return this.http
      .post<QuoteSimulation>('/api/quotes/simulations', {
        currency: this.draft().currency,
        businessType: this.draft().businessType,
        insuredValues: [...values, ...points],
      })
      .pipe(
        catchError((err: HttpErrorResponse) => {
          if (err.error?.code === 'UNSUPPORTED_CURRENCY') this.validation(err.error);
          this.simulationFailed.set(true);
          return EMPTY;
        }),
      );
  }
  private originalValue = 0;
  private prepareOptions() {
    const { min, max } = this.limits();
    const value = this.draft().insuredValue ?? min;
    this.originalValue = value;
    this.values.set(
      [0.8, 1, 1.2].map((m) => Math.max(min, Math.min(max, Math.round((value * m) / min) * min))),
    );
    this.selected.set(1);
  }
  protected compare() {
    this.prepareOptions();
    this.step.set(3);
    this.recalculate();
  }
  protected back() {
    if (this.step() === 4) {
      this.step.set(3);
      if (!this.result()) this.recalculate();
      return;
    }
    this.requests.next(null);
    this.step.update((s) => s - 1);
  }
  protected reviewSelection(skip = false) {
    const option = this.result()?.options[this.selected()];
    if (!skip && !option) return;
    this.requests.next(null);
    this.change('insuredValue', skip ? this.originalValue : option!.insuredValue);
    this.step.set(4);
  }

  constructor() {
    this.requests
      .pipe(
        switchMap((delay) =>
          delay === null
            ? EMPTY
            : (delay ? timer(delay) : of(0)).pipe(switchMap(() => this.simulate())),
        ),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((result) => {
        this.result.set(result);
        if (!this.catalog().markets.length) {
          this.fallbackMarket.set(result);
        }
      });

    const now = new Date();
    const day = new Date(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()));
    this.today = iso(day);
    if (this.browser)
      this.http
        .get<QuoteMarkets>('/api/quotes/markets')
        .pipe(takeUntilDestroyed(this.destroy))
        .subscribe({
          next: (catalog) => {
            this.catalog.set(catalog);
            if (!this.draft().insuredValue) this.selectMarket(catalog.defaultCurrency || 'EUR');
          },
          error: () => {
            /* The backend can still validate a default EUR quote. */
          },
        });
    if (this.browser) {
      const unload = (event: BeforeUnloadEvent) => {
        if (this.dirty && !this.saved()) {
          event.preventDefault();
          event.returnValue = true;
        }
      };
      window.addEventListener('beforeunload', unload);
      this.destroy.onDestroy(() => window.removeEventListener('beforeunload', unload));
    }
    const initial = initialData('quote');
    if (this.auth.hasPermission('QUOTE_READ') && /^[a-f0-9-]{36}$/i.test(this.source)) {
      if (initial === undefined) this.load();
      else if (initial) this.prefill(initial);
      else this.failed.set(true);
    }
  }
  protected load() {
    this.loading.set(true);
    this.failed.set(false);
    this.http
      .get<QuoteView>('/api/quotes/' + this.source)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (q) => this.prefill(q),
        error: () => {
          this.loading.set(false);
          this.failed.set(true);
        },
      });
  }
  private prefill(q: QuoteView) {
    this.manualId = !!q.businessIdType;
    this.draft.set({
      ...blank,
      currency: q.insuredValue.currency,
      businessIdType: q.businessIdType ?? 'VAT',
      businessIdNumber: q.businessIdNumber ?? '',
      businessName: q.businessName,
      businessType: q.businessType,
      insuredValue: q.insuredValue.amount,
    });
    this.selectMarket(q.insuredValue.currency);
    this.loading.set(false);
  }
  canLeave() {
    return (
      !this.browser ||
      !this.dirty ||
      !!this.saved() ||
      window.confirm(this.content()?.texts.wizard.leave)
    );
  }
  protected change<K extends Field>(field: K, value: (typeof blank)[K]) {
    this.dirty = true;
    this.draft.update((d) => ({ ...d, [field]: value }));
    this.errors.update((e) => ({ ...e, [field]: undefined }));
    this.failure.set(null);
  }
  protected end(start: string) {
    const date = new Date(start + 'T00:00:00Z');
    const day = date.getUTCDate();
    date.setUTCMonth(date.getUTCMonth() + this.market().months);
    // Clamp a leap-day anniversary to February 28 before subtracting a day.
    if (date.getUTCDate() !== day) date.setUTCDate(0);
    date.setUTCDate(date.getUTCDate() - 1);
    return iso(date);
  }
  protected ready(q: QuoteView) {
    return (
      !q.manualReviewRequired &&
      q.status === 'OPEN' &&
      ['APPROVED', 'NOT_REQUIRED'].includes(q.reviewStatus)
    );
  }
  protected advance() {
    if (this.step() === 1 && this.businessValid()) this.step.set(2);
    else if (this.step() === 2 && this.businessValid() && this.amountValid() && this.dateValid())
      this.compare();
    else if (this.step() === 3) this.reviewSelection();
    else if (this.step() === 4) this.submit();
  }

  private submit() {
    if (this.busy() || this.saved() || !this.valid()) return;
    const { businessName, businessType, insuredValue, startDate, reason } = this.draft();
    if (!businessType || insuredValue === null) return;
    const body: CreateQuoteRequest = {
      businessName: businessName.trim(),
      currency: this.draft().currency,
      businessIdType: this.draft().businessIdType,
      businessIdNumber: this.normalizedId()!,
      businessType,
      insuredValue,
      startDate,
      reason: reason.trim(),
    };
    const signature = JSON.stringify(body);
    const key = this.keys.get(signature) ?? crypto.randomUUID();
    this.keys.set(signature, key);
    this.busy.set(true);
    this.failure.set(null);
    this.errors.set({});
    this.http
      .post<QuoteCommandResult>('/api/quotes', body, { headers: { 'Idempotency-Key': key } })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (result) => {
          this.saved.set(result);
          this.busy.set(false);
          this.step.set(5);
          this.refresh();
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          if (e.status === 403) this.failure.set('permissions');
          else if (e.status < 400 || e.status >= 500) this.failure.set('unknown');
          else this.validation(e.error);
        },
      });
  }
  protected readonly detail = signal('');
  protected readonly range = computed(() => {
    const c = this.content();
    if (!c || !this.market().known) return '';
    const money = new Intl.NumberFormat(c.format.locale, {
      style: 'currency',
      currency: this.market().currency,
      maximumFractionDigits: 0,
    });
    return fill(c.texts.wizard.range, {
      min: money.format(this.limits().min),
      max: money.format(this.limits().max),
    });
  });
  protected remaining(expires: string) {
    return Math.max(0, Math.ceil((Date.parse(expires) - Date.now()) / 86400000));
  }
  private validation(
    problem: {
      code?: string;
      detail?: string;
      errors?: { field?: string; message?: string }[];
    } | null,
  ) {
    const errors: Partial<Record<Field, string>> = {};
    if (Array.isArray(problem?.errors)) {
      for (const item of problem.errors) {
        if (item?.field && Object.hasOwn(blank, item.field) && typeof item.message === 'string')
          errors[item.field as Field] = item.message;
      }
    }
    const detail = typeof problem?.detail === 'string' ? problem.detail : '';
    this.detail.set(detail);
    const w = this.content()?.texts.wizard;
    if (problem?.code === 'INVALID_START_DATE')
      errors.startDate = w ? fill(w.dates, { min: this.today, max: this.latest }) : detail;
    if (problem?.code === 'INVALID_INSURED_VALUE') errors.insuredValue = this.range() || detail;
    if (problem?.code === 'INVALID_BUSINESS_ID') errors.businessIdNumber = w?.idError || detail;
    if (problem?.code === 'UNSUPPORTED_CURRENCY') errors.currency = w?.currencyError || detail;
    this.errors.set(errors);
    if (
      errors.businessIdNumber ||
      errors.businessIdType ||
      errors.businessName ||
      errors.businessType
    )
      this.step.set(1);
    else if (errors.currency || errors.insuredValue || errors.startDate) this.step.set(2);
    else if (!errors.reason) this.failure.set('invalid');
  }
  protected refresh() {
    const result = this.saved();
    if (!result || !this.content()?.permissions.readQuotes) return;
    this.poll?.unsubscribe();
    this.poll = this.tracker
      .watchQuote(result.quoteId, result.aggregateVersion)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe((q) => this.quote.set(q));
  }
  protected reset() {
    this.poll?.unsubscribe();
    this.errors.set({});
    this.failure.set(null);
    this.detail.set('');
    this.keys.clear();
    this.budget.set(null);
    this.minimum.set(null);
    this.result.set(null);
    this.dirty = false;
    this.saved.set(null);
    this.quote.set(null);
    this.idTouched.set(false);
    this.manualId = false;
    this.editIdentification.set(false);
    this.draft.set(blank);
    this.selectMarket(this.catalog().defaultCurrency);
    this.step.set(1);
  }
}
