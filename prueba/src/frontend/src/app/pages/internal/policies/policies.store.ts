import { HttpClient } from '@angular/common/http';
import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { ActivatedRoute, Router } from '@angular/router';
import type { Page } from '@shared/contracts/common.contract';
import { POLICY_STATUSES, type PolicySummary } from '@shared/contracts/policy.contract';

import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../../../shared/util/icons';
import { initialData } from '../../../shared/util/render-data';

@Injectable()
export class PoliciesStore {
  readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  readonly router = inject(Router);
  readonly content = injectPageContent('policies', (t) => t.title);
  readonly statuses = POLICY_STATUSES;
  status = inject(ActivatedRoute).snapshot.queryParams['status'] || '';
  name = '';
  number = '';
  readonly data = signal(initialData('policies'));
  private filters: Record<string, string> = this.status ? { status: this.status } : {};
  constructor() {
    if (this.data() === undefined) this.load();
  }
  search() {
    this.filters = {};
    if (this.status) this.filters['status'] = this.status;
    if (this.name.trim()) this.filters['businessName'] = this.name.trim();
    if (this.number.trim()) this.filters['policyNumber'] = this.number.trim();
    this.load();
  }
  load(page = 0) {
    this.data.set(undefined);
    this.http
      .get<Page<PolicySummary>>('/api/policies', { params: { ...this.filters, page, size: 10 } })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (page) => this.data.set(page),
        error: () => this.data.set(null),
      });
  }
}
