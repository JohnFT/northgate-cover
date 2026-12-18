import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { type QuoteMarkets, type QuoteView } from '@shared/contracts/quote.contract';
import { AuthService } from '../../../core/auth/auth.service';
import { initialData } from '../../../shared/util/render-data';

import { blank } from './quote-form';
import { QuotePreview } from './quote-preview';
import { QuoteSubmission } from './quote-submission';
@Injectable()
export class NewQuoteStore extends QuotePreview {
  private readonly auth = inject(AuthService);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  readonly reviewer =
    this.auth.hasPermission('QUOTE_APPROVE') || this.auth.hasPermission('QUOTE_REJECT');
  readonly loading = signal(false);
  readonly failed = signal(false);
  private readonly source = inject(ActivatedRoute).snapshot.queryParams['from'];
  private readonly submission = new QuoteSubmission(this);
  readonly busy = this.submission.busy;
  readonly saved = this.submission.saved;
  readonly quote = this.submission.quote;
  refresh() {
    this.submission.refresh();
  }
  compare() {
    this.prepareOptions();
    this.step.set(3);
    this.recalculate();
  }
  back() {
    if (this.step() === 4) {
      this.step.set(3);
      if (!this.result()) this.recalculate();
      return;
    }
    this.requests.next(null);
    this.step.update((s) => s - 1);
  }
  reviewSelection(skip = false) {
    const option = this.result()?.options[this.selected()];
    if (!skip && !option) return;
    this.requests.next(null);
    this.change('insuredValue', skip ? this.originalValue : option!.insuredValue);
    this.step.set(4);
  }
  constructor() {
    super();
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
  load() {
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
  ready(q: QuoteView) {
    return (
      !q.manualReviewRequired &&
      q.status === 'OPEN' &&
      ['APPROVED', 'NOT_REQUIRED'].includes(q.reviewStatus)
    );
  }
  advance() {
    if (this.step() === 1 && this.businessValid()) this.step.set(2);
    else if (this.step() === 2 && this.businessValid() && this.amountValid() && this.dateValid())
      this.compare();
    else if (this.step() === 3) this.reviewSelection();
    else if (this.step() === 4) this.submission.submit();
  }
  remaining(expires: string) {
    return Math.max(0, Math.ceil((Date.parse(expires) - Date.now()) / 86400000));
  }
  reset() {
    this.submission.reset();
    this.errors.set({});
    this.failure.set(null);
    this.detail.set('');
    this.budget.set(null);
    this.minimum.set(null);
    this.result.set(null);
    this.dirty = false;
    this.idTouched.set(false);
    this.manualId = false;
    this.editIdentification.set(false);
    this.draft.set(blank);
    this.selectMarket(this.catalog().defaultCurrency);
    this.step.set(1);
  }
}
