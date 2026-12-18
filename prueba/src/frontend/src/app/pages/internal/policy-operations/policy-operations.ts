import { CurrencyInput } from '../../../shared/ui/currency-input';
import { Router, RouterLink } from '@angular/router';
import { Subscription, switchMap, timer } from 'rxjs';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import type { Money } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type {
  CancelSimulation,
  EndorseSimulation,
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
  imports: [CurrencyInput, FormsModule, RouterLink, ...FORMAT_PIPES],
  templateUrl: './policy-operations.html',
})
export class PolicyOperations {
  readonly details = input.required<PolicyDetails>();
  readonly content = input.required<PageContent<'record'>>();
  /** The policy once its projection includes the command just accepted. */
  readonly updated = output<PolicyDetails>();

  protected factor(value: number) {
    return new Intl.NumberFormat(this.content().format.locale, {
      minimumFractionDigits: 2,
      maximumFractionDigits: 10,
    }).format(value);
  }
  protected readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly tracker = inject(ProjectionTracker);
  private readonly destroy = inject(DestroyRef);

  readonly operation = input.required<PolicyAction>();
  private readonly router = inject(Router);
  protected readonly allowed = computed(() => {
    const can = this.content().permissions;
    const { summary, latestCancellation } = this.details();
    if (this.operation() === 'withdraw')
      return (
        can.withdrawCancellation &&
        summary.status === 'CANCELLATION_SCHEDULED' &&
        latestCancellation?.status === 'SCHEDULED'
      );
    return (
      summary.status === 'ACTIVE' &&
      !summary.scheduledCancellationDate &&
      latestCancellation?.status !== 'SCHEDULED' &&
      (this.operation() === 'endorse' ? can.endorsePolicy : can.cancelPolicy)
    );
  });
  protected readonly preview = signal<EndorseSimulation | CancelSimulation | null>(null);
  protected readonly calculating = signal(false);
  protected readonly previewError = signal<string | null>(null);
  protected notes = '';
  private pending?: Subscription;

  protected simulate() {
    this.pending?.unsubscribe();
    this.preview.set(null);
    this.previewError.set(null);
    this.error.set(null);
    this.calculating.set(false);
    const action = this.operation();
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
          this.http.post<EndorseSimulation | CancelSimulation>(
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
              ? this.content().texts.wizard.simulationError
              : this.problem(e),
          );
        },
      });
  }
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

  protected submit() {
    const action = this.operation();
    if (
      this.busy() ||
      this.syncing() ||
      !this.allowed() ||
      (action !== 'withdraw' && !this.preview())
    )
      return;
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
          this.preview.set(null);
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
              complete: () => {
                this.syncing.set(false);
                if (!this.destroy.destroyed && action !== 'withdraw')
                  void this.router.navigate(['/policies', id]);
              },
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
