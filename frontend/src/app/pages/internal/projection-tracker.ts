import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Subject, firstValueFrom } from 'rxjs';
import type { QuoteView } from '@shared/contracts/quote.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { AuthService } from '../../core/auth/auth.service';

@Injectable({ providedIn: 'root' })
export class ProjectionTracker {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  readonly message = signal('');
  readonly delayed = signal(false);
  readonly synced = new Subject<void>();
  private pending = new Map<string, () => Promise<boolean>>();
  private running = false;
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
    this.delayed.set(false);
    this.message.set('Saved. Updating your workspace…');
    const deadline = Date.now() + 10000;
    for (const ms of [250, 500, 1000, 2000, 3000, 3000]) {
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
    this.delayed.set(!!this.pending.size);
    this.message.set(this.pending.size ? 'Saved. Some changes are still processing.' : '');
    this.synced.next();
  }
}
