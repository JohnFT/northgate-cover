import type { Subscription } from 'rxjs';

import { HttpClient } from '@angular/common/http';
import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { ActivatedRoute } from '@angular/router';
import { BUSINESS_TYPES, type Page } from '@shared/contracts/common.contract';
import {
  QUOTE_REVIEW_STATUSES,
  QUOTE_STATUSES,
  reviewFilters,
  type QuoteView,
} from '@shared/contracts/quote.contract';

import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../../../shared/util/icons';
import { initialData } from '../../../shared/util/render-data';

@Injectable()
export class QuotesStore {
  readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  readonly review = !!inject(ActivatedRoute).snapshot.data['review'];
  readonly content = injectPageContent('quotes', (t) => (this.review ? t.reviewTitle : t.title));
  readonly statuses = QUOTE_STATUSES;
  readonly reviews = QUOTE_REVIEW_STATUSES;
  readonly types = BUSINESS_TYPES;
  readonly page = signal<Page<QuoteView> | null>(null);
  readonly selected = signal<QuoteView | null>(null);
  readonly loading = signal(false);
  readonly error = signal<'denied' | 'unavailable' | null>(null);
  name = '';
  status = '';
  reviewStatus = '';
  type = '';
  private filters: Record<string, string> = {};

  readonly views = ['pending', 'history'] as const;
  readonly history = signal(false);
  private request?: Subscription;
  ready = false;
  constructor() {
    const route = inject(ActivatedRoute);
    const params = route.snapshot.queryParams;
    if (this.review) {
      this.history.set(params['view'] === 'history');
      route.queryParams.pipe(takeUntilDestroyed(this.destroy)).subscribe((query) => {
        const history = query['view'] === 'history';
        if (history === this.history()) return;
        this.history.set(history);
        this.load();
      });
    } else {
      this.ready = params['readyToIssue'] === 'true';
      this.status = params['status'] || '';
      this.reviewStatus = params['reviewStatus'] || '';
    }
    this.collect();
    const first = initialData('quotes');
    if (first === undefined) this.load();
    else if (first) this.page.set(first);
    else this.error.set('unavailable');
  }
  search() {
    if (this.loading()) return;
    this.collect();
    this.load();
  }
  private collect() {
    this.filters = {};
    if (this.ready) this.filters['readyToIssue'] = 'true';
    if (this.name.trim()) this.filters['businessName'] = this.name.trim();
    if (this.type) this.filters['businessType'] = this.type;
    if (!this.ready && this.status) this.filters['status'] = this.status;
    if (!this.ready && this.reviewStatus) this.filters['reviewStatus'] = this.reviewStatus;
  }

  load(page = 0) {
    this.request?.unsubscribe();
    this.loading.set(true);
    this.selected.set(null);
    this.error.set(null);
    this.page.set(null);
    const params = {
      ...this.filters,
      page,
      size: 10,
      ...(this.review ? reviewFilters[this.history() ? 'history' : 'pending'] : {}),
    };
    this.request = this.http
      .get<Page<QuoteView>>('/api/quotes', { params })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (data) => {
          this.page.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.error.set(err.status === 403 ? 'denied' : 'unavailable');
        },
      });
  }
}
