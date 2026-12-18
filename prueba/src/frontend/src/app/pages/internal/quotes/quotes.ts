import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CountPipe, FillPipe } from '../../../core/content/format.pipes';
import { Pagination } from '../../../shared/ui/pagination/pagination';
import { PathIcon } from '../../../shared/ui/path-icon/path-icon';
import { RetryAlert } from '../../../shared/ui/retry-alert/retry-alert';
import { QuotesFilters } from './components/quotes-filters/quotes-filters';
import { QuotesTable } from './components/quotes-table/quotes-table';
import { QuotesStore } from './quotes.store';

@Component({
  selector: 'app-quotes',
  providers: [QuotesStore],
  imports: [
    QuotesFilters,
    QuotesTable,
    PathIcon,
    RetryAlert,
    Pagination,
    RouterLink,
    CountPipe,
    FillPipe,
  ],
  templateUrl: './quotes.html',
})
export class Quotes {
  readonly store = inject(QuotesStore);
}
