import { CurrencyPipe, DatePipe, isPlatformServer, TitleCasePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  REQUEST_CONTEXT,
  TransferState,
  inject,
  makeStateKey,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  BUSINESS_TYPES,
  QUOTE_STATUSES,
  QUOTE_REVIEW_STATUSES,
  type Page,
  type QuoteView,
} from '@shared/contracts/quote.contract';
import type { SsrRequestContext } from '../../core/auth/ssr-request-context';

@Component({
  selector: 'app-quotes',
  imports: [CurrencyPipe, DatePipe, TitleCasePipe, FormsModule],
  templateUrl: './quotes.html',
  styleUrl: './quotes.scss',
})
export class Quotes {
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  protected readonly review = !!inject(ActivatedRoute).snapshot.data['review'];
  protected readonly statuses = QUOTE_STATUSES;
  protected readonly reviews = QUOTE_REVIEW_STATUSES;
  protected readonly types = BUSINESS_TYPES;
  protected readonly page = signal<Page<QuoteView> | null>(null);
  protected readonly selected = signal<QuoteView | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal('');
  protected name = '';
  protected status = '';
  protected reviewStatus = '';
  protected type = '';
  private filters: Record<string, string> = {};

  constructor() {
    const state = inject(TransferState);
    const key = makeStateKey<Page<QuoteView> | null>(this.review ? 'risk.queue' : 'quotes.list');
    const server = isPlatformServer(inject(PLATFORM_ID));
    if (server) {
      const context = inject(REQUEST_CONTEXT) as SsrRequestContext | null;
      state.set(key, context?.quotes ?? null);
    }
    if (state.hasKey(key)) {
      this.page.set(state.get(key, null));
      if (!server) state.remove(key);
      if (!this.page()) this.error.set('Unable to load quotations.');
    } else this.load();
  }

  protected search() {
    if (this.loading()) return;
    this.filters = {};
    if (this.name.trim()) this.filters['businessName'] = this.name.trim();
    if (this.type) this.filters['businessType'] = this.type;
    if (this.status) this.filters['status'] = this.status;
    if (this.reviewStatus) this.filters['reviewStatus'] = this.reviewStatus;
    this.load();
  }

  protected load(page = 0) {
    if (this.loading()) return;
    this.loading.set(true);
    this.selected.set(null);
    this.error.set('');
    this.page.set(null);
    const params = {
      ...this.filters,
      page,
      size: 10,
      ...(this.review ? { status: 'OPEN', reviewStatus: 'PENDING' } : {}),
    };
    this.http
      .get<Page<QuoteView>>('/api/quotes', { params })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (data) => {
          this.page.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.error.set(err.status === 403 ? 'Access denied.' : 'Unable to load quotations.');
        },
      });
  }
}
