import { Component, inject, input, output } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FilterBar } from '../../../../../shared/ui/filter-bar/filter-bar';

import { FormsModule } from '@angular/forms';
import { QuotesStore } from '../../quotes.store';

@Component({
  selector: 'app-quotes-filters',
  host: { class: 'contents' },
  imports: [FilterBar, FormsModule],
  templateUrl: './quotes-filters.html',
})
export class QuotesFilters {
  readonly store = inject(QuotesStore);
  readonly content = input.required<PageContent<'quotes'>>();
  readonly searchRequested = output<void>();
}
