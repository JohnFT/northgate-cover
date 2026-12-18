import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { MarketsStore } from '../../markets.store';
import { MarketCard } from '../market-card/market-card';
@Component({
  selector: 'app-market-list',
  host: { class: 'contents' },
  imports: [MarketCard],
  templateUrl: './market-list.html',
})
export class MarketList {
  readonly store = inject(MarketsStore);
  readonly content = input.required<PageContent<'markets'>>();
}
