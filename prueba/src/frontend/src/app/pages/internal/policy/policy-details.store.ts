import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  afterNextRender,
  computed,
  DestroyRef,
  inject,
  Injectable,
  Injector,
  PLATFORM_ID,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import type { Money, Page } from '@shared/contracts/common.contract';
import type {
  PolicyDetails,
  PolicySummary,
  PolicyVersion,
  PremiumMovement,
} from '@shared/contracts/policy.contract';
import { initialData } from '../../../shared/util/render-data';
import { readPeriod } from './endorsement-period';
@Injectable()
export class PolicyDetailsStore {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly destroy = inject(DestroyRef);
  readonly entry = signal<PremiumMovement | null>(null);
  readonly refund = signal<Money | null>(null);
  readonly ledgerFailed = signal(false);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  private readonly injector = inject(Injector);
  private showPolicy(value: PolicyDetails) {
    if (this.route.fragment === 'movements') {
      afterNextRender(() => document.getElementById('movements')?.scrollIntoView(), {
        injector: this.injector,
      });
    }
    this.details.set(value);

    if (this.browser) this.onLoaded(value);
  }
  private onLoaded: (value: PolicyDetails) => void = () => {};
  loadRefund(value: PolicyDetails) {
    if (
      value.summary.status === 'CANCELLATION_SCHEDULED' &&
      value.latestCancellation?.status === 'SCHEDULED'
    )
      this.loadEntry();
  }
  loadEntry(page = 0) {
    this.ledgerFailed.set(false);
    this.http
      .get<Page<PremiumMovement>>('/api/policies/' + this.id + '/movements', {
        params: { page, size: 100 },
      })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (ledger) => {
          const entry = ledger.content.find((x) =>
            this.route.params['movementId']
              ? x.movementId === this.route.params['movementId']
              : this.route.params['version']
                ? x.type === 'ENDORSEMENT' &&
                  String(x.policyVersionNumber) === this.route.params['version']
                : x.type === 'CANCELLATION' &&
                  x.cancellationId === this.details()?.latestCancellation?.cancellationId,
          );
          if (entry) {
            if (entry.type === 'CANCELLATION' && !this.route.params['movementId'])
              this.refund.set({ ...entry.amount, amount: Math.abs(entry.amount.amount) });
            else this.entry.set(entry);
          } else if (page + 1 < ledger.totalPages) this.loadEntry(page + 1);
          else this.ledgerFailed.set(true);
        },
        error: () => this.ledgerFailed.set(true),
      });
  }
  readonly details = signal<PolicyDetails | null>(null);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly id = this.route.params['id'];
  start(onLoaded?: (value: PolicyDetails) => void) {
    if (onLoaded) this.onLoaded = onLoaded;
    const initial = initialData('policy');
    if (!this.id) return;
    if (initial === undefined) this.load();
    else if (initial) this.showPolicy(initial);
    else this.failed.set(true);
  }
  version(n: number | null | undefined) {
    return this.details()?.versions.find((v) => v.versionNumber === n);
  }
  period(n: number | null) {
    if (!this.browser || !n) return null;
    return readPeriod(this.id, n);
  }
  /** The pending endorsement: the latest version not withdrawn, when it takes effect after the as-of date. */
  readonly pending = computed(() => {
    const d = this.details();
    const latest = d?.versions
      .filter((v) => !v.withdrawnAt)
      .reduce<PolicyVersion | null>(
        (a, v) => (!a || v.versionNumber > a.versionNumber ? v : a),
        null,
      );
    return latest && d && latest.versionNumber > 1 && latest.effectiveDate > d.summary.asOf
      ? latest
      : null;
  });
  versionStatus(s: PolicySummary, v: PolicyVersion) {
    if (s.currentVersionNumber === v.versionNumber) return 'currentVersion';
    const covered = !s.scheduledCancellationDate || v.effectiveDate < s.scheduledCancellationDate;
    return covered && s.status !== 'CANCELLED' && v.effectiveDate > s.asOf
      ? 'futureVersion'
      : 'pastVersion';
  }

  load() {
    if (!/^[a-f0-9-]{36}$/i.test(this.id)) {
      this.failed.set(true);
      return;
    }
    this.failed.set(false);
    this.loading.set(true);
    this.http
      .get<PolicyDetails>('/api/policies/' + this.id)
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (value) => {
          this.showPolicy(value);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.failed.set(true);
        },
      });
  }
}
