import { CurrencyPipe, DatePipe, DecimalPipe, TitleCasePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { initialData } from './render-data';
import {
  quoteKeys,
  quoteQueries,
  policyKeys,
  policyQueries,
  type Section,
  type DashboardData,
} from '@shared/contracts/dashboard';
import { ProjectionTracker } from './projection-tracker';

const queries = { ...quoteQueries, ...policyQueries };
const cards = [
  {
    key: 'active',
    label: 'Active policies',
    icon: 'M12 2 4 5v7q0 6 8 10 8-4 8-10V5zM8 12l3 3 5-6',
  },
  { key: 'open', label: 'Open quotations', icon: 'M5 3h14v18H5zM8 8h8M8 12h8M8 16h5' },
  { key: 'pending', label: 'Pending reviews', icon: 'M12 2a10 10 0 1 0 .01 0M12 6v6l4 2' },
  { key: 'issued', label: 'Issued quotations', icon: 'M20 12v8H4V4h10M9 10l3 3 9-9' },
] as const;
const groups = [
  { key: 'ready', label: 'Ready to issue' },
  { key: 'pending', label: 'Pending review' },
  { key: 'rejected', label: 'Rejected' },
  { key: 'expired', label: 'Expired' },
  { key: 'scheduled', label: 'Scheduled cancellations' },
] as const;

@Component({
  selector: 'app-overview',
  imports: [RouterLink, CurrencyPipe, DatePipe, DecimalPipe, TitleCasePipe],
  templateUrl: './overview.html',
  styleUrl: './workspace.scss',
})
export class Overview {
  protected readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  protected readonly tracker = inject(ProjectionTracker);
  protected readonly canQuote = this.auth.hasPermission('QUOTE_READ');
  protected readonly canPolicy = this.auth.hasPermission('POLICY_READ');
  protected readonly create = this.auth.hasPermission('QUOTE_CREATE');
  protected readonly issue = this.auth.hasPermission('POLICY_ISSUE');
  private readonly keys: Section[] = [
    ...(this.canQuote ? quoteKeys : []),
    ...(this.canPolicy ? policyKeys : []),
  ];
  protected readonly cards = cards.filter((c) => this.keys.includes(c.key));
  protected readonly groups = groups.filter((g) => this.keys.includes(g.key));
  protected readonly data = signal<DashboardData>({});
  protected readonly loading = computed(() =>
    this.keys.some((key) => this.data()[key] === undefined),
  );
  protected readonly clear = computed(() =>
    this.groups.every((g) => this.data()[g.key]?.totalElements === 0),
  );
  protected readonly filters = Object.fromEntries(
    this.keys.map((key) => {
      const { size, ...params } = queries[key];
      return [key, params];
    }),
  );
  constructor() {
    const data = initialData('dashboard');
    if (data) this.data.set(data);
    else this.refresh();
    this.tracker.synced.pipe(takeUntilDestroyed()).subscribe(() => this.refresh());
  }
  protected refresh() {
    for (const key of this.keys) this.retry(key);
  }
  private readonly versions = new Map<Section, number>();
  protected retry(key: Section) {
    const version = (this.versions.get(key) ?? 0) + 1;
    this.versions.set(key, version);
    this.data.update((d) => ({ ...d, [key]: undefined }));
    const update = (page: DashboardData[Section]) => {
      if (this.versions.get(key) === version) this.data.update((d) => ({ ...d, [key]: page }));
    };
    this.http
      .get<NonNullable<DashboardData[Section]>>(
        key in policyQueries ? '/api/policies' : '/api/quotes',
        { params: queries[key] },
      )
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({ next: update, error: () => update(null) });
  }
}
