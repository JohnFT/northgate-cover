import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, computed, inject, signal, type Signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import type { PageContent } from '@shared/contracts/content.contract';
import type { CancelSimulation, EndorseSimulation } from '@shared/contracts/policy.contract';
import { Subscription, switchMap, timer } from 'rxjs';
import { PolicyDetailsStore } from './policy-details.store';

import { PATHS, type PolicyAction } from './policy-operation';
type Codes = keyof PageContent<'record'>['texts']['operations']['codes'];
type Simulation<A extends PolicyAction> = A extends 'endorse'
  ? EndorseSimulation
  : A extends 'cancel'
    ? CancelSimulation
    : never;
export class PolicyPreview<A extends PolicyAction> {
  protected readonly store = inject(PolicyDetailsStore);
  readonly refund = this.store.refund;
  protected details() {
    return this.store.details()!;
  }
  protected content() {
    return this.pageContent()!;
  }
  protected readonly http = inject(HttpClient);
  protected readonly destroy = inject(DestroyRef);
  constructor(
    protected readonly action: A,
    protected readonly pageContent: Signal<PageContent<'record'> | null | undefined>,
  ) {}
  readonly allowed = computed(() => {
    const can = this.content().permissions;
    const { summary, latestCancellation } = this.details();
    if (this.action === 'withdraw')
      return (
        can.withdrawCancellation &&
        summary.status === 'CANCELLATION_SCHEDULED' &&
        latestCancellation?.status === 'SCHEDULED' &&
        latestCancellation.effectiveDate > summary.asOf
      );
    return (
      summary.status === 'ACTIVE' &&
      !summary.scheduledCancellationDate &&
      latestCancellation?.status !== 'SCHEDULED' &&
      (this.action === 'endorse' ? can.endorsePolicy : can.cancelPolicy)
    );
  });
  readonly preview = signal<Simulation<A> | null>(null);
  readonly calculating = signal(false);
  readonly previewError = signal<string | null>(null);
  notes = '';
  private pending?: Subscription;

  simulate() {
    this.pending?.unsubscribe();
    this.preview.set(null);
    this.previewError.set(null);
    this.error.set(null);
    this.calculating.set(false);
    const action = this.action;
    const s = this.details().summary;
    const effectiveDate = this.effectiveDate;
    if (
      !this.allowed() ||
      action === 'withdraw' ||
      !effectiveDate ||
      effectiveDate < this.minDate() ||
      effectiveDate > s.coverageEndDate
    )
      return;
    if (action === 'endorse' && !(this.insuredValue && this.insuredValue > 0)) return;
    const body =
      action === 'endorse' ? { effectiveDate, insuredValue: this.insuredValue } : { effectiveDate };
    this.calculating.set(true);
    this.pending = timer(300)
      .pipe(
        switchMap(() =>
          this.http.post<Simulation<A>>(
            '/api/policies/' + s.policyId + PATHS[action] + '/simulation',
            body,
          ),
        ),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe({
        next: (value) => {
          this.preview.set(value);
          this.calculating.set(false);
        },
        error: (e: HttpErrorResponse) => {
          this.calculating.set(false);
          this.previewError.set(
            e.status >= 500 || !e.status
              ? action === 'endorse'
                ? this.content().texts.screen.errorMessage
                : this.content().texts.wizard.simulationError
              : this.problem(e),
          );
        },
      });
  }
  /** Effective dates the backend accepts: today (business date) to coverage end. */
  readonly minDate = computed(() => {
    const s = this.details().summary;
    return s.asOf > s.coverageStartDate ? s.asOf : s.coverageStartDate;
  });

  insuredValue: number | null = null;
  effectiveDate = '';
  reason = '';
  readonly error = signal<string | null>(null);
  protected problem(e: HttpErrorResponse) {
    const t = this.content().texts;
    const code = (e.error as { code?: string } | null)?.code;
    const codes = t.operations.codes as Record<string, string>;
    if (code && code in codes) return codes[code as Codes];
    if (e.status === 401 || e.status === 403) return t.errors.permissions;
    if (e.status >= 400 && e.status < 500) return t.errors.invalid;
    return t.errors.unconfirmed;
  }
}
