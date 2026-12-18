import type { Subscription } from 'rxjs';
import { NgTemplateOutlet } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BUSINESS_TYPES, type Page } from '@shared/contracts/common.contract';
import {
  reviewFilters,
  QUOTE_REVIEW_STATUSES,
  QUOTE_STATUSES,
  type QuoteView,
} from '@shared/contracts/quote.contract';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../icons';
import { initialData } from '../render-data';

@Component({
  selector: 'app-quotes',
  imports: [FormsModule, NgTemplateOutlet, RouterLink, ...FORMAT_PIPES],
  templateUrl: './quotes.html',
})
export class Quotes {
  protected readonly icons = ICONS;
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  protected readonly review = !!inject(ActivatedRoute).snapshot.data['review'];
  protected readonly content = injectPageContent('quotes', (t) =>
    this.review ? t.reviewTitle : t.title,
  );
  protected readonly statuses = QUOTE_STATUSES;
  protected readonly reviews = QUOTE_REVIEW_STATUSES;
  protected readonly types = BUSINESS_TYPES;
  protected readonly page = signal<Page<QuoteView> | null>(null);
  protected readonly selected = signal<QuoteView | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<'denied' | 'unavailable' | null>(null);
  protected name = '';
  protected status = '';
  protected reviewStatus = '';
  protected type = '';
  private filters: Record<string, string> = {};

  protected readonly views = ['pending', 'history'] as const;
  protected readonly history = signal(false);
  private request?: Subscription;
  protected ready = false;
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
  protected search() {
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

  protected load(page = 0) {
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
