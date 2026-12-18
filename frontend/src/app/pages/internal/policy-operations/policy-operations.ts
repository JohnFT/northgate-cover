import { NgTemplateOutlet } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import type { Money } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type {
  CancelPolicyResult,
  EndorsePolicyResult,
  PolicyDetails,
  WithdrawCancellationResult,
} from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { ICONS } from '../icons';
import { ProjectionTracker } from '../projection-tracker';

export type PolicyAction = 'endorse' | 'cancel' | 'withdraw';
type Result = EndorsePolicyResult | CancelPolicyResult | WithdrawCancellationResult;
/** What the last accepted command did, for the confirmation message. */
interface Done {
  readonly action: PolicyAction;
  readonly version: number | null;
  readonly date: string | null;
  /** Signed: charges positive, refunds negative. */
  readonly impact: Money;
}
type Codes = keyof PageContent<'record'>['texts']['operations']['codes'];

const PATHS: Record<PolicyAction, string> = {
  endorse: '/endorsements',
  cancel: '/cancel',
  withdraw: '/cancellation/withdraw',
};

/**
 * Endorsement (R03), cancellation and withdrawal (R04) forms of one policy. The rules shown here only guide the user: the
 * backend validates every command again and its error code is what we show.
 */
@Component({
  selector: 'app-policy-operations',
  imports: [FormsModule, NgTemplateOutlet, ...FORMAT_PIPES],
  templateUrl: './policy-operations.html',
})
export class PolicyOperations {
  readonly details = input.required<PolicyDetails>();
  readonly content = input.required<PageContent<'record'>>();
  /** The policy once its projection includes the command just accepted. */
  readonly updated = output<PolicyDetails>();

  protected readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);

  /** The actions this user may take on the policy as it is today. */
  protected readonly actions = computed<readonly PolicyAction[]>(() => {
    const can = this.content().permissions;
    const { summary, latestCancellation } = this.details();
    const inForce = summary.status === 'ACTIVE' || summary.status === 'CANCELLATION_SCHEDULED';
    const scheduled = latestCancellation?.status === 'SCHEDULED';
    const list: PolicyAction[] = [];
    if (inForce && can.endorsePolicy) list.push('endorse');
    if (inForce && !scheduled && can.cancelPolicy) list.push('cancel');
    if (scheduled && can.withdrawCancellation) list.push('withdraw');
    return list;
  });
  /** May this user change policies at all (to explain why there is no form)? */
  protected readonly mayChange = computed(() => {
    const can = this.content().permissions;
    return can.endorsePolicy || can.cancelPolicy || can.withdrawCancellation;
  });
  private readonly chosen = signal<PolicyAction | null>(null);
  protected readonly action = computed(() => {
    const actions = this.actions();
    const chosen = this.chosen();
    return chosen && actions.includes(chosen) ? chosen : (actions[0] ?? null);
  });
  /** Effective dates the backend accepts: today (business date) to coverage end. */
  protected readonly minDate = computed(() => {
    const s = this.details().summary;
    return s.asOf > s.coverageStartDate ? s.asOf : s.coverageStartDate;
  });

  protected insuredValue: number | null = null;
  protected effectiveDate = '';
  protected reason = '';
  protected readonly busy = signal(false);
  protected readonly syncing = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly done = signal<Done | null>(null);
  private previous = '';
  private key = '';

  protected choose(action: PolicyAction) {
    this.chosen.set(action);
    this.error.set(null);
  }

  protected submit() {
    const action = this.action();
    if (this.busy() || !action) return;
    const t = this.content().texts;
    const body = this.body(action);
    if (!body) {
      this.error.set(t.form.required);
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
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.done.set(this.describe(action, result));
          this.insuredValue = null;
          this.effectiveDate = '';
          this.reason = '';
          this.previous = '';
          this.syncing.set(true);
          this.tracker
            .watchPolicy(id, result.aggregateVersion)
            .pipe(takeUntilDestroyed(this.destroy))
            .subscribe({
              next: (value) => this.updated.emit(value),
              complete: () => this.syncing.set(false),
            });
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
    if (action === 'withdraw') return { reason };
    if (!this.effectiveDate) return null;
    if (action === 'cancel') return { effectiveDate: this.effectiveDate, reason };
    if (this.insuredValue === null || !(this.insuredValue > 0)) return null;
    return { insuredValue: this.insuredValue, effectiveDate: this.effectiveDate, reason };
  }

  private describe(action: PolicyAction, result: Result): Done {
    return {
      action,
      version: 'policyVersionNumber' in result ? result.policyVersionNumber : null,
      date: 'effectiveDate' in result && action === 'cancel' ? result.effectiveDate : null,
      impact: { amount: result.financialImpact, currency: result.currency },
    };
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
