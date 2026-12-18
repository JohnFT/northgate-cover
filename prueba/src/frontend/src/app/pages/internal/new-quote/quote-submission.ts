import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  type CreateQuoteRequest,
  type QuoteCommandResult,
  type QuoteView,
} from '@shared/contracts/quote.contract';
import { type Subscription } from 'rxjs';
import { ProjectionTracker } from '../../../shared/util/projection-tracker';

import type { QuoteForm } from './quote-form';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';
export class QuoteSubmission {
  constructor(private readonly form: QuoteForm) {}
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  private readonly tracker = inject(ProjectionTracker);
  private readonly keys = new Map<string, string>();
  private poll?: Subscription;
  readonly busy = signal(false);
  readonly saved = signal<QuoteCommandResult | null>(null);
  readonly quote = signal<QuoteView | null>(null);
  submit() {
    if (this.busy() || this.saved() || !this.form.valid()) return;
    const { businessName, businessType, insuredValue, startDate, reason } = this.form.draft();
    if (!businessType || insuredValue === null) return;
    const body: CreateQuoteRequest = {
      businessName: businessName.trim(),
      currency: this.form.draft().currency,
      businessIdType: this.form.draft().businessIdType,
      businessIdNumber: this.form.normalizedId()!,
      businessType,
      insuredValue,
      startDate,
      reason: reason.trim(),
    };
    const signature = JSON.stringify(body);
    const key = this.keys.get(signature) ?? newIdempotencyKey();
    this.keys.set(signature, key);
    this.busy.set(true);
    this.form.failure.set(null);
    this.form.errors.set({});
    this.http
      .post<QuoteCommandResult>('/api/quotes', body, { headers: { 'Idempotency-Key': key } })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (result) => {
          this.saved.set(result);
          this.busy.set(false);
          this.form.step.set(5);
          this.refresh();
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          if (e.status === 403) this.form.failure.set('permissions');
          else if (e.status < 400 || e.status >= 500) this.form.failure.set('unknown');
          else this.form.validation(e.error);
        },
      });
  }
  refresh() {
    const result = this.saved();
    if (!result || !this.form.content()?.permissions.readQuotes) return;
    this.poll?.unsubscribe();
    this.poll = this.tracker
      .watchQuote(result.quoteId, result.aggregateVersion)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe((q) => this.quote.set(q));
  }
  reset() {
    this.poll?.unsubscribe();
    this.keys.clear();
    this.saved.set(null);
    this.quote.set(null);
  }
}
