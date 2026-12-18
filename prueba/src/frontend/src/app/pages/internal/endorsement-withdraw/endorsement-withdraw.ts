import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import type { WithdrawEndorsementResult } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ConfirmCheckbox } from '../../../shared/ui/confirm-checkbox/confirm-checkbox';
import { InfoNote } from '../../../shared/ui/info-note/info-note';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { ReasonSelect } from '../../../shared/ui/reason-select/reason-select';
import { ResultBanner } from '../../../shared/ui/result-banner/result-banner';
import { SummaryCard } from '../../../shared/ui/summary-card/summary-card';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';
import { ProjectionTracker } from '../../../shared/util/projection-tracker';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyDetailsStore } from '../policy/policy-details.store';

/** Withdraws (annuls) the pending endorsement before it takes effect: the backend records a compensating movement. */
@Component({
  selector: 'app-endorsement-withdraw',
  imports: [
    PolicyLoadStatus,
    PageHeader,
    SummaryCard,
    InfoNote,
    ReasonSelect,
    ConfirmCheckbox,
    ResultBanner,
    RouterLink,
    FormsModule,
    ...FORMAT_PIPES,
  ],
  templateUrl: './endorsement-withdraw.html',
  providers: [PolicyDetailsStore],
})
export class EndorsementWithdraw {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.withdrawEndorsement);
  readonly versionNumber = Number(inject(ActivatedRoute).snapshot.params['version']);
  private readonly http = inject(HttpClient);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);

  /** The version to withdraw, only while it is the pending endorsement. */
  readonly target = computed(() => {
    const pending = this.store.pending();
    return pending?.versionNumber === this.versionNumber ? pending : null;
  });
  readonly result = signal<WithdrawEndorsementResult | null>(null);
  readonly busy = signal(false);
  readonly syncing = signal(false);
  readonly error = signal<string | null>(null);
  reason = '';
  confirmed = false;
  private previous = '';
  private key = '';

  constructor() {
    this.store.start();
  }

  submit() {
    const t = this.content()?.texts;
    const reason = this.reason.trim();
    if (!t || !this.target() || this.busy() || this.result() || !this.confirmed || !reason) return;
    // Same reason → same key: a retry after an unknown outcome is safe.
    if (this.previous !== reason) {
      this.key = newIdempotencyKey();
      this.previous = reason;
    }
    const id = this.store.id;
    this.busy.set(true);
    this.error.set(null);
    this.http
      .post<WithdrawEndorsementResult>(
        `/api/policies/${id}/endorsements/${this.versionNumber}/withdraw`,
        { reason },
        { headers: { 'Idempotency-Key': this.key } },
      )
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (value) => {
          this.busy.set(false);
          this.result.set(value);
          this.syncing.set(true);
          this.tracker
            .watchPolicy(id, value.aggregateVersion)
            .pipe(takeUntilDestroyed(this.destroy))
            .subscribe({
              next: (details) => this.store.details.set(details),
              complete: () => this.syncing.set(false),
            });
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          const code = e.error?.code as keyof typeof t.operations.codes | undefined;
          this.error.set((code && t.operations.codes[code]) || t.errors.unconfirmed);
        },
      });
  }
}
