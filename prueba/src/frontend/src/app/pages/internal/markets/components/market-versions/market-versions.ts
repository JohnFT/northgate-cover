import { EmptyRow } from '../../../../../shared/ui/empty-row/empty-row';
import { TableHeader } from '../../../../../shared/ui/table-header/table-header';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { ICONS } from '../../../../../shared/util/icons';
import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, FillPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import type { CurrencyMarkets } from '../../markets.store';
import { MarketsStore } from '../../markets.store';

@Component({
  selector: 'app-market-versions',
  host: { class: 'contents' },
  imports: [EmptyRow, TableHeader, PathIcon, MoneyPipe, DayPipe, FillPipe],
  templateUrl: './market-versions.html',
})
export class MarketVersions {
  readonly icons = ICONS;
  readonly store = inject(MarketsStore);
  readonly currency = input.required<CurrencyMarkets>();
  readonly content = input.required<PageContent<'markets'>>();
}
