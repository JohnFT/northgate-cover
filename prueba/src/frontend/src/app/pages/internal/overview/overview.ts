import { NgTemplateOutlet } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

import {
  policyKeys,
  policyQueries,
  quoteKeys,
  quoteQueries,
  type DashboardData,
  type Section,
} from '@shared/contracts/dashboard';
import { AuthService } from '../../../core/auth/auth.service';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../icons';
import { ProjectionTracker } from '../projection-tracker';
import { initialData } from '../render-data';

const queries = { ...quoteQueries, ...policyQueries };
const CARDS = [
  { key: 'active', icon: 'M12 2 4 5v7q0 6 8 10 8-4 8-10V5zM8 12l3 3 5-6' },
  { key: 'open', icon: 'M5 3h14v18H5zM8 8h8M8 12h8M8 16h5' },
  { key: 'pending', icon: 'M12 2a10 10 0 1 0 .01 0M12 6v6l4 2' },
  { key: 'issued', icon: 'M20 12v8H4V4h10M9 10l3 3 9-9' },
] as const;
const GROUPS = ['ready', 'pending', 'rejected', 'expired', 'scheduled'] as const;
/** The query of each section without its page size: the filters of its "view all" link. */
const FILTERS = Object.fromEntries(
  Object.entries(queries).map(([key, { size: _size, ...params }]) => [key, params]),
) as Record<Section, Record<string, string | boolean>>;

@Component({
  selector: 'app-overview',
  imports: [NgTemplateOutlet, RouterLink, ...FORMAT_PIPES],
  templateUrl: './overview.html',
})
export class Overview {
  protected readonly auth = inject(AuthService);
  protected readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  protected readonly tracker = inject(ProjectionTracker);
  protected readonly content = injectPageContent('overview', (t) => t.title);
  protected readonly filters = FILTERS;

  /** The sections the user's permissions let the page show. */
  private readonly keys = computed<Section[]>(() => {
    const can = this.content()?.permissions;
    return can
      ? [...(can.readQuotes ? quoteKeys : []), ...(can.readPolicies ? policyKeys : [])]
      : [];
  });
  protected readonly icons = ICONS;
  protected readonly cards = computed(() => CARDS.filter((c) => this.keys().includes(c.key)));
  protected readonly groups = computed(() => GROUPS.filter((g) => this.keys().includes(g)));
  protected readonly data = signal<DashboardData>({});
  protected readonly loading = computed(() =>
    this.keys().some((key) => this.data()[key] === undefined),
  );
  protected readonly clear = computed(() =>
    this.groups().every((g) => this.data()[g]?.totalElements === 0),
  );

  constructor() {
    const initial = initialData('dashboard');
    if (initial) this.data.set(initial);
    // After a client navigation: load once the permissions are known
    let loaded = !!initial;
    effect(() => {
      if (loaded || !this.keys().length) return;
      loaded = true;
      untracked(() => this.refresh());
    });
    this.tracker.synced.pipe(takeUntilDestroyed()).subscribe(() => this.refresh());
  }

  protected refresh() {
    for (const key of this.keys()) this.retry(key);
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
