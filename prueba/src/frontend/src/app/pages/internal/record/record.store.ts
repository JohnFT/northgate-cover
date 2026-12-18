import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { ActivatedRoute, Router } from '@angular/router';
import type {
  PolicyIssuedResult,
  QuoteCommandResult,
  QuoteView,
} from '@shared/contracts/quote.contract';
import { AuthService } from '../../../core/auth/auth.service';

import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../../../shared/util/icons';
import { ProjectionTracker } from '../../../shared/util/projection-tracker';
import { initialData } from '../../../shared/util/render-data';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';

@Injectable()
export class RecordPageStore {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly router = inject(Router);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);
  readonly kind = 'quote';
  readonly content = injectPageContent('record', (t) => t.titles[this.kind]);
  readonly quote = signal<QuoteView | null>(null);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly busy = signal(false);
  readonly error = signal<'required' | 'permissions' | 'invalid' | 'unconfirmed' | null>(null);
  readonly icons = ICONS;
  /** A decision was accepted; the quote is refreshed once the projection catches up. */
  readonly decided = signal(false);
  reason = '';
  private readonly id = this.route.params['id'];
  private previous = '';
  private key = '';
  constructor() {
    const initial = initialData('quote');
    if (!this.id) return;
    if (initial === undefined) this.load();
    else if (initial) this.show(initial);
    else this.failed.set(true);
  }
  private show(value: QuoteView) {
    this.quote.set(value);
  }
  load() {
    if (!/^[a-f0-9-]{36}$/i.test(this.id)) {
      this.failed.set(true);
      return;
    }
    this.failed.set(false);
    this.loading.set(true);
    this.http
      .get<QuoteView>('/api/quotes/' + this.id)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (value) => {
          this.show(value);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.failed.set(true);
        },
      });
  }
  eligible(q: QuoteView) {
    return (
      q.status === 'OPEN' &&
      ['APPROVED', 'NOT_REQUIRED'].includes(q.reviewStatus) &&
      q.startDate >= q.evaluatedAt.slice(0, 10)
    );
  }
  /** Days until the quotation expires (0 once past). */
  remaining(expires: string) {
    return Math.max(0, Math.ceil((Date.parse(expires) - Date.now()) / 86400000));
  }
  /** Coverage end as the backend's PolicyTerm: start + 1 year − 1 day. */
  end(start: string) {
    const date = new Date(start + 'T00:00:00Z');
    const day = date.getUTCDate();
    date.setUTCFullYear(date.getUTCFullYear() + 1);
    if (date.getUTCDate() !== day) date.setUTCDate(0);
    date.setUTCDate(date.getUTCDate() - 1);
    return date.toISOString().slice(0, 10);
  }
  pastStart(q: QuoteView) {
    return q.startDate < q.evaluatedAt.slice(0, 10);
  }
  /** The decisions the user may take on this quote now. */
  actions(q: QuoteView): readonly Action[] {
    const can = this.content()?.permissions;
    if (!can || q.status !== 'OPEN') return [];
    if (q.reviewStatus === 'PENDING')
      return [
        ...(can.approveQuote ? ['approve' as const] : []),
        ...(can.rejectQuote ? ['reject' as const] : []),
      ];
    return this.eligible(q) && can.issuePolicy ? ['issue'] : [];
  }
  submit(action: Action) {
    if (this.busy()) return;
    const q = this.quote();
    if (!q || !this.actions(q).includes(action)) return;
    const reason = this.reason.trim();
    if (!reason) {
      this.error.set('required');
      return;
    }
    const body = { reason };
    // Same action and reason → same key: a retry after an unknown outcome is safe.
    const signature = action + JSON.stringify(body);
    if (this.previous !== signature) {
      this.key = newIdempotencyKey();
      this.previous = signature;
    }
    this.busy.set(true);
    this.error.set(null);
    this.http
      .post<PolicyIssuedResult | QuoteCommandResult>(
        '/api/quotes/' + this.id + '/' + action,
        body,
        { headers: { 'Idempotency-Key': this.key } },
      )
      .subscribe({
        next: (result) => {
          if ('policyId' in result) {
            this.tracker.track(this.id, result.aggregateVersion, result.policyId);
            if (!this.destroy.destroyed) void this.router.navigateByUrl('/');
            return;
          }
          this.busy.set(false);
          this.decided.set(true);
          this.reason = '';
          this.tracker
            .watchQuote(this.id, result.aggregateVersion)
            .pipe(takeUntilDestroyed(this.destroy))
            .subscribe({
              next: (value) => this.quote.set(value),
              complete: () => this.decided.set(false),
            });
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          this.error.set(
            e.status === 403
              ? 'permissions'
              : e.status >= 400 && e.status < 500
                ? 'invalid'
                : 'unconfirmed',
          );
        },
      });
  }
}

type Action = 'issue' | 'approve' | 'reject';
