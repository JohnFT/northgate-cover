import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, FillPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import type { CurrencyMarkets } from '../../markets.store';
import { MarketsStore } from '../../markets.store';

@Component({
  selector: 'app-market-versions',
  host: { class: 'contents' },
  imports: [MoneyPipe, DayPipe, FillPipe],
  templateUrl: './market-versions.html',
})
export class MarketVersions {
  readonly store = inject(MarketsStore);
  readonly currency = input.required<CurrencyMarkets>();
  readonly content = input.required<PageContent<'markets'>>();
}
