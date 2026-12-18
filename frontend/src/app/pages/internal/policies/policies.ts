import { NgTemplateOutlet } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import type { Page } from '@shared/contracts/common.contract';
import { POLICY_STATUSES, type PolicySummary } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../icons';
import { initialData } from '../render-data';

@Component({
  selector: 'app-policies',
  imports: [FormsModule, NgTemplateOutlet, RouterLink, ...FORMAT_PIPES],
  templateUrl: './policies.html',
})
export class Policies {
  protected readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  protected readonly router = inject(Router);
  protected readonly content = injectPageContent('policies', (t) => t.title);
  protected readonly statuses = POLICY_STATUSES;
  protected status = inject(ActivatedRoute).snapshot.queryParams['status'] || '';
  protected name = '';
  protected number = '';
  protected readonly data = signal(initialData('policies'));
  private filters: Record<string, string> = this.status ? { status: this.status } : {};
  constructor() {
    if (this.data() === undefined) this.load();
  }
  protected search() {
    this.filters = {};
    if (this.status) this.filters['status'] = this.status;
    if (this.name.trim()) this.filters['businessName'] = this.name.trim();
    if (this.number.trim()) this.filters['policyNumber'] = this.number.trim();
    this.load();
  }
  protected load(page = 0) {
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
