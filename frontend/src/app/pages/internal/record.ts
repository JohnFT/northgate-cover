import { Component, DestroyRef, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { CurrencyPipe, DatePipe, TitleCasePipe } from '@angular/common';
import { RouterLink, ActivatedRoute, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/auth/auth.service';
import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import type {
  QuoteView,
  PolicyIssuedResult,
  QuoteCommandResult,
} from '@shared/contracts/quote.contract';
import { initialData } from './render-data';
import { ProjectionTracker } from './projection-tracker';

@Component({
  selector: 'app-record',
  imports: [FormsModule, RouterLink, CurrencyPipe, DatePipe, TitleCasePipe],
  templateUrl: './record.html',
  styleUrls: ['./workspace.scss', './record-fields.scss'],
})
export class RecordPage {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly router = inject(Router);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);
  protected readonly create = this.route.data['create'] === true;
  protected readonly policy = this.route.data['policy'] === true;
  protected readonly types = BUSINESS_TYPES;
  protected readonly quote = signal<QuoteView | null>(null);
  protected readonly details = signal<PolicyDetails | null>(null);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected name = '';
  protected type: BusinessType = 'OFFICE';
  protected amount: number | null = null;
  protected start = '';
  protected days: number | null = null;
  protected reason = '';
  private readonly id =
    this.route.params['id'] ||
    (this.create && this.auth.hasPermission('QUOTE_READ') ? this.route.queryParams['from'] : null);
  private previous = '';
  private key = '';
  constructor() {
    const initial = initialData(this.policy ? 'policy' : 'quote');
    if (!this.id) return;
    if (initial === undefined) this.load();
    else if (initial) this.show(initial);
    else this.failed.set(true);
  }
  private show(value: QuoteView | PolicyDetails) {
    if ('summary' in value) this.details.set(value);
    else {
      this.quote.set(value);
      if (this.create) {
        this.name = value.businessName;
        this.type = value.businessType;
        this.amount = value.insuredValue.amount;
      }
    }
  }
  protected load() {
    if (!/^[a-f0-9-]{36}$/i.test(this.id)) {
      this.failed.set(true);
      return;
    }
    this.failed.set(false);
    this.loading.set(true);
    this.http
      .get<QuoteView | PolicyDetails>((this.policy ? '/api/policies/' : '/api/quotes/') + this.id)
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
  protected eligible(q: QuoteView) {
    return (
      q.status === 'OPEN' &&
      ['APPROVED', 'NOT_REQUIRED'].includes(q.reviewStatus) &&
      q.startDate >= q.evaluatedAt.slice(0, 10)
    );
  }
  protected submit() {
    if (this.busy()) return;
    const q = this.quote();
    if (!this.create && (!q || !this.eligible(q) || !this.auth.hasPermission('POLICY_ISSUE')))
      return;
    const reason = this.reason.trim();
    if (!reason || (this.create && !this.name.trim())) {
      this.error.set('Please fill in the required fields.');
      return;
    }
    const body = this.create
      ? {
          businessName: this.name.trim(),
          businessType: this.type,
          insuredValue: this.amount,
          startDate: this.start,
          validityDays: this.days,
          reason,
        }
      : { reason };
    const signature = JSON.stringify(body);
    if (this.previous !== signature) {
      this.previous = signature;
      this.key = crypto.randomUUID();
    }
    this.busy.set(true);
    this.error.set('');
    this.http
      .post<QuoteCommandResult | PolicyIssuedResult>(
        this.create ? '/api/quotes' : '/api/quotes/' + this.id + '/issue',
        body,
        { headers: { 'Idempotency-Key': this.key } },
      )
      .subscribe({
        next: (result) => {
          if ('policyId' in result)
            this.tracker.track(this.id, result.aggregateVersion, result.policyId);
          else this.tracker.track(result.quoteId, result.aggregateVersion);
          if (!this.destroy.destroyed) void this.router.navigateByUrl('/');
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          this.error.set(
            e.status === 403
              ? 'Your session or permissions changed. Refresh the page.'
              : e.status >= 400 && e.status < 500
                ? e.error?.detail || 'Check the entered details and quotation status.'
                : 'Unable to confirm the operation. Retry without changing the form to check the same request.',
          );
        },
      });
  }
}
