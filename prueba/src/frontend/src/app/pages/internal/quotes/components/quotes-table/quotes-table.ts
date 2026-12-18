import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { Page } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type { QuoteView } from '@shared/contracts/quote.contract';
import { DayPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import { EmptyRow } from '../../../../../shared/ui/empty-row/empty-row';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { StatusChip } from '../../../../../shared/ui/status-chip/status-chip';
import { TableHeader } from '../../../../../shared/ui/table-header/table-header';
import { QuotesStore } from '../../quotes.store';

@Component({
  selector: 'app-quotes-table',
  host: { class: 'contents' },
  imports: [TableHeader, PathIcon, StatusChip, EmptyRow, RouterLink, MoneyPipe, DayPipe],
  templateUrl: './quotes-table.html',
})
export class QuotesTable {
  readonly store = inject(QuotesStore);
  readonly items = input.required<Page<QuoteView>>();
  readonly content = input.required<PageContent<'quotes'>>();
}
