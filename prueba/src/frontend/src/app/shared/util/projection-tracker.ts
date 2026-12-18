import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import type { QuoteView } from '@shared/contracts/quote.contract';
import {
  EMPTY,
  Subject,
  catchError,
  concatMap,
  filter,
  firstValueFrom,
  from,
  switchMap,
  take,
  takeUntil,
  timer,
} from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';

const BACKOFF = [250, 500, 1000, 2000, 3000, 3000];

@Injectable({ providedIn: 'root' })
export class ProjectionTracker {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  /** updating while it checks, delayed when changes are still pending after it gave up. */
  readonly state = signal<'idle' | 'updating' | 'delayed'>('idle');
  readonly synced = new Subject<void>();
  private pending = new Map<string, () => Promise<boolean>>();
  private running = false;
  /** Emits the quote once its projection reaches `version`; completes after 10 s at most. */
  watchQuote(id: string, version: number) {
    return this.watch<QuoteView>(
      '/api/quotes/' + id,
      (q) => q.projectedAggregateVersion >= version,
    );
  }
  /** Emits the policy once its projection reaches `version`; completes after 10 s at most. */
  watchPolicy(id: string, version: number) {
    return this.watch<PolicyDetails>(
      '/api/policies/' + id,
      (p) => p.summary.projectedAggregateVersion >= version,
    );
  }
  private watch<T>(url: string, caughtUp: (value: T) => boolean) {
    return from([0, ...BACKOFF]).pipe(
      concatMap((delay) =>
        timer(delay).pipe(
          switchMap(() => this.http.get<T>(url, { timeout: 2500 })),
          catchError(() => EMPTY),
        ),
      ),
      filter(caughtUp),
      take(1),
      takeUntil(timer(10000)),
    );
  }
  track(quoteId: string, version: number, policyId?: string) {
    const user = this.auth.user();
    const readQuote = this.auth.hasPermission('QUOTE_READ');
    const readPolicy = this.auth.hasPermission('POLICY_READ');
    this.pending.set(quoteId, async () => {
      if (user !== this.auth.user()) return true;
      if (policyId && readPolicy) {
        const policy = await firstValueFrom(
          this.http.get<PolicyDetails>('/api/policies/' + policyId, { timeout: 2500 }),
        );
        if (policy.summary.projectedAggregateVersion < version) return false;
      }
      if (!readQuote) return true;
      const quote = await firstValueFrom(
        this.http.get<QuoteView>('/api/quotes/' + quoteId, { timeout: 2500 }),
      );
      return policyId
        ? quote.status === 'ISSUED' && quote.policyId === policyId
        : quote.projectedAggregateVersion >= version;
    });
    void this.retry();
  }
  async retry() {
    if (this.running) return;
    this.running = true;
    this.state.set('updating');
    const deadline = Date.now() + 10000;
    for (const ms of BACKOFF) {
      if (Date.now() >= deadline) break;
      await new Promise((resolve) => setTimeout(resolve, ms));
      await Promise.all(
        [...this.pending].map(async ([id, check]) => {
          try {
            if ((await check()) && this.pending.get(id) === check) this.pending.delete(id);
          } catch {
            /* Newly created projections may temporarily return 404. */
          }
        }),
      );
      if (!this.pending.size) break;
    }
    this.running = false;
    this.state.set(this.pending.size ? 'delayed' : 'idle');
    this.synced.next();
  }
}
