import { NgTemplateOutlet, isPlatformBrowser } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import type { Subscription } from 'rxjs';
import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import {
  QUOTE_MARKET,
  type CreateQuoteRequest,
  type QuoteCommandResult,
  type QuoteView,
} from '@shared/contracts/quote.contract';
import { AuthService } from '../../core/auth/auth.service';
import { fill, FORMAT_PIPES } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';
import { ProjectionTracker } from './projection-tracker';
import { initialData } from './render-data';

const blank = {
  businessName: '',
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
  protected readonly market = QUOTE_MARKET;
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
  protected readonly latest: string;
  protected readonly businessValid = computed(() => {
    const { businessName, businessType } = this.draft();
    return !!businessName.trim() && businessName.trim().length <= 255 && !!businessType;
  });
  protected readonly amountValid = computed(() => {
    const n = this.draft().insuredValue;
    return n !== null && n >= this.market.min && n <= this.market.max;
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
  constructor() {
    const now = new Date();
    const day = new Date(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()));
    this.today = iso(day);
    day.setUTCDate(day.getUTCDate() + this.market.advanceDays);
    this.latest = iso(day);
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
    this.draft.set({
      ...blank,
      businessName: q.businessName,
      businessType: q.businessType,
      insuredValue: q.insuredValue.amount,
    });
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
    date.setUTCMonth(date.getUTCMonth() + this.market.months);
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
    else if (this.step() === 2 && this.amountValid() && this.dateValid()) this.step.set(3);
    else if (this.step() === 3) this.submit();
  }

  private submit() {
    if (this.busy() || this.saved() || !this.valid()) return;
    const { businessName, businessType, insuredValue, startDate, reason } = this.draft();
    if (!businessType || insuredValue === null) return;
    const body: CreateQuoteRequest = {
      businessName: businessName.trim(),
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
          this.step.set(4);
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
    if (!c) return '';
    const money = new Intl.NumberFormat(c.format.locale, {
      style: 'currency',
      currency: this.market.currency,
      maximumFractionDigits: 0,
    });
    return fill(c.texts.wizard.range, {
      min: money.format(this.market.min),
      max: money.format(this.market.max),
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
    this.errors.set(errors);
    if (errors.businessName || errors.businessType) this.step.set(1);
    else if (errors.insuredValue || errors.startDate) this.step.set(2);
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
    this.dirty = false;
    this.saved.set(null);
    this.quote.set(null);
    this.draft.set(blank);
    this.step.set(1);
  }
}
