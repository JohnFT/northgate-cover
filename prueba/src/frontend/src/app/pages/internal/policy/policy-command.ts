import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { afterRenderEffect, inject, signal, untracked, type Signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import type { PageContent } from '@shared/contracts/content.contract';
import type {
  CancelPolicyResult,
  EndorsePolicyResult,
  EndorseSimulation,
  PolicyDetails,
  WithdrawCancellationResult,
} from '@shared/contracts/policy.contract';
import { ProjectionTracker } from '../../../shared/util/projection-tracker';
import { rememberPeriod } from './endorsement-period';

import { PATHS, commandBody, type PolicyAction } from './policy-operation';
import { PolicyPreview } from './policy-preview';
import { newIdempotencyKey } from '../../../shared/util/idempotency-key';
export type { PolicyAction } from './policy-operation';
type Result = EndorsePolicyResult | CancelPolicyResult | WithdrawCancellationResult;
/** What the last accepted command did, for the confirmation message. */
interface Done {
  readonly result: Result;
  readonly reason: string;
  readonly comparison: EndorseSimulation | null;
}
export class PolicyCommand<A extends PolicyAction = PolicyAction> extends PolicyPreview<A> {
  private readonly tracker = inject(ProjectionTracker);
  confirming = false;
  private location = inject(Location);

  constructor(action: A, pageContent: Signal<PageContent<'record'> | null | undefined>) {
    super(action, pageContent);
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
  readonly busy = signal(false);
  readonly syncing = signal(false);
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
    const body = commandBody(action, this);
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
      this.key = newIdempotencyKey();
      this.previous = signature;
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
}
