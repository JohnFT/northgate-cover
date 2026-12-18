import { NgTemplateOutlet } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import type {
  PolicyDetails,
  PolicySummary,
  PolicyVersion,
} from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../icons';
import { PolicyMovements } from '../policy-movements/policy-movements';
import { PolicyOperations } from '../policy-operations/policy-operations';
import { initialData } from '../render-data';

@Component({
  selector: 'app-policy',
  imports: [NgTemplateOutlet, RouterLink, PolicyOperations, PolicyMovements, ...FORMAT_PIPES],
  templateUrl: './policy.html',
})
export class Policy {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly destroy = inject(DestroyRef);
  protected readonly operation = this.route.data['operation'] as 'endorse' | 'cancel' | undefined;
  protected readonly content = injectPageContent('record', (t) =>
    this.operation ? t.screen[this.operation] : t.titles.policy,
  );
  protected readonly tabs = ['overview', 'endorsements', 'movements', 'history'] as const;
  protected tab: (typeof this.tabs)[number] = 'movements';
  protected withdraw = false;
  protected readonly icons = ICONS;
  protected readonly details = signal<PolicyDetails | null>(null);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  protected readonly id = this.route.params['id'];
  constructor() {
    const initial = initialData('policy');
    if (!this.id) return;
    if (initial === undefined) this.load();
    else if (initial) this.details.set(initial);
    else this.failed.set(true);
  }
  protected versionStatus(s: PolicySummary, v: PolicyVersion) {
    if (s.currentVersionNumber === v.versionNumber) return 'currentVersion';
    const covered = !s.scheduledCancellationDate || v.effectiveDate < s.scheduledCancellationDate;
    return covered && s.status !== 'CANCELLED' && v.effectiveDate > s.asOf
      ? 'futureVersion'
      : 'pastVersion';
  }

  protected load() {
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
          this.details.set(value);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.failed.set(true);
        },
      });
  }
}
