import { Component, DestroyRef, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { RouterLink, ActivatedRoute, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/auth/auth.service';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import type { QuoteView, PolicyIssuedResult } from '@shared/contracts/quote.contract';
import { FORMAT_PIPES } from '../../core/content/format.pipes';
import { injectPageContent } from '../../core/content/page-content';
import { initialData } from './render-data';
import { ProjectionTracker } from './projection-tracker';

@Component({
  selector: 'app-record',
  imports: [FormsModule, RouterLink, ...FORMAT_PIPES],
  templateUrl: './record.html',
})
export class RecordPage {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly router = inject(Router);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);
  protected readonly policy = this.route.data['policy'] === true;
  protected readonly kind = this.policy ? 'policy' : 'quote';
  protected readonly content = injectPageContent('record', (t) => t.titles[this.kind]);
  protected readonly quote = signal<QuoteView | null>(null);
  protected readonly details = signal<PolicyDetails | null>(null);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<'required' | 'permissions' | 'invalid' | 'unconfirmed' | null>(
    null,
  );
  protected reason = '';
  private readonly id = this.route.params['id'];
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
    else this.quote.set(value);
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
    if (!q || !this.eligible(q) || !this.content()?.permissions.issuePolicy) return;
    const reason = this.reason.trim();
    if (!reason) {
      this.error.set('required');
      return;
    }
    const body = { reason };
    const signature = JSON.stringify(body);
    if (this.previous !== signature) {
      this.previous = signature;
      this.key = crypto.randomUUID();
    }
    this.busy.set(true);
    this.error.set(null);
    this.http
      .post<PolicyIssuedResult>('/api/quotes/' + this.id + '/issue', body, {
        headers: { 'Idempotency-Key': this.key },
      })
      .subscribe({
        next: (result) => {
          this.tracker.track(this.id, result.aggregateVersion, result.policyId);
          if (!this.destroy.destroyed) void this.router.navigateByUrl('/');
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
