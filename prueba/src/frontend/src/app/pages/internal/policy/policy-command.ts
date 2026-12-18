import { Location } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import {
  DestroyRef,
  afterRenderEffect,
  computed,
  inject,
  signal,
  untracked,
  type Signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import type { PageContent } from '@shared/contracts/content.contract';
import type {
  CancelPolicyResult,
  CancelSimulation,
  EndorsePolicyResult,
  EndorseSimulation,
  PolicyDetails,
  WithdrawCancellationResult,
} from '@shared/contracts/policy.contract';
import { Subscription, switchMap, timer } from 'rxjs';
import { ProjectionTracker } from '../../../shared/util/projection-tracker';
import { rememberPeriod } from './endorsement-period';
import { PolicyDetailsStore } from './policy-details.store';

export type PolicyAction = 'endorse' | 'cancel' | 'withdraw';
type Result = EndorsePolicyResult | CancelPolicyResult | WithdrawCancellationResult;
/** What the last accepted command did, for the confirmation message. */
interface Done {
  readonly result: Result;
  readonly reason: string;
  readonly comparison: EndorseSimulation | null;
}
type Codes = keyof PageContent<'record'>['texts']['operations']['codes'];

const PATHS: Record<PolicyAction, string> = {
  endorse: '/endorsements',
  cancel: '/cancel',
  withdraw: '/cancellation/withdraw',
};

type Simulation<A extends PolicyAction> = A extends 'endorse'
  ? EndorseSimulation
  : A extends 'cancel'
    ? CancelSimulation
    : never;
export class PolicyCommand<A extends PolicyAction = PolicyAction> {
  private readonly store = inject(PolicyDetailsStore);
  readonly refund = this.store.refund;
  private details() {
    return this.store.details()!;
  }
  private content() {
    return this.pageContent()!;
  }
  private readonly http = inject(HttpClient);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);

  confirming = false;
  private location = inject(Location);

  constructor(
    private readonly action: A,
    private readonly pageContent: Signal<PageContent<'record'> | null | undefined>,
  ) {
    const restore = afterRenderEffect(() => {
      if (!this.store.details() || !this.pageContent()) return;
      restore.destroy();
      untracked(() => {
        const saved = (this.location.getState() as { receipt?: Done })?.receipt;
        if (!saved || saved.result.policyId !== this.details().summary.policyId) return;
        const result = saved.result;
        if (this.action !== ('policyVersionNumber' in result ? 'endorse' : 'withdraw')) return;
        this.done.set(saved);
        if (this.details().summary.projectedAggregateVersion >= result.aggregateVersion)
          this.refreshed.set(this.details());
        else this.refresh(result.aggregateVersion);
      });
    });
  }
  readonly refreshed = signal<PolicyDetails | null>(null);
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
  readonly busy = signal(false);
  readonly syncing = signal(false);
  readonly error = signal<string | null>(null);
  readonly done = signal<Done | null>(null);
  private previous = '';
  private key = '';

  submit() {
    const action = this.action;
    const preview = this.preview();
    if (
      this.done() ||
      (action === 'withdraw' && !this.refund()) ||
      this.busy() ||
      this.syncing() ||
      !this.allowed() ||
      (action !== 'withdraw' && !preview)
    )
      return;
    const t = this.content().texts;
    const body = this.body(action);
    if (!body) {
      this.error.set(t.form.required);
      return;
    }
    if (action === 'withdraw' && !this.confirming) {
      return;
    }
    // Same action and body → same key: a retry after an unknown outcome is safe.
    const signature = action + JSON.stringify(body);
    if (this.previous !== signature) {
      this.previous = signature;
      this.key = crypto.randomUUID();
    }
    const id = this.details().summary.policyId;
    this.busy.set(true);
    this.error.set(null);
    this.done.set(null);
    this.http
      .post<Result>('/api/policies/' + id + PATHS[action], body, {
        headers: { 'Idempotency-Key': this.key },
      })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.done.set({
            reason: body.reason,
            result,
            comparison: preview && 'financialImpact' in preview ? preview : null,
          });
          if ('policyVersionNumber' in result && preview && 'financialImpact' in preview)
            rememberPeriod(id, result.policyVersionNumber, preview);
          if (action !== 'cancel') {
            this.location.replaceState(this.location.path(true), '', {
              ...(this.location.getState() as object),
              receipt: this.done(),
            });
          }
          this.refresh(result.aggregateVersion);
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          this.error.set(this.problem(e));
        },
      });
  }

  /** The request body, or null when a required field is missing. */
  private body(action: PolicyAction) {
    const reason = this.reason.trim();
    if (!reason) return null;
    if (action === 'cancel') {
      const combined = this.notes.trim() ? reason + ' — ' + this.notes.trim() : reason;
      return combined.length <= 500 && this.effectiveDate
        ? { effectiveDate: this.effectiveDate, reason: combined }
        : null;
    }
    if (action === 'withdraw') return { reason };
    if (!this.effectiveDate) return null;

    if (this.insuredValue === null || !(this.insuredValue > 0)) return null;
    return { insuredValue: this.insuredValue, effectiveDate: this.effectiveDate, reason };
  }

  refresh(version: number) {
    this.syncing.set(true);
    this.tracker
      .watchPolicy(this.details().summary.policyId, version)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (value) => {
          this.refreshed.set(value);
          this.store.details.set(value);
        },
        complete: () => this.syncing.set(false),
      });
  }

  private problem(e: HttpErrorResponse) {
    const t = this.content().texts;
    const code = (e.error as { code?: string } | null)?.code;
    const codes = t.operations.codes as Record<string, string>;
    if (code && code in codes) return codes[code as Codes];
    if (e.status === 401 || e.status === 403) return t.errors.permissions;
    if (e.status >= 400 && e.status < 500) return t.errors.invalid;
    return t.errors.unconfirmed;
  }
}
