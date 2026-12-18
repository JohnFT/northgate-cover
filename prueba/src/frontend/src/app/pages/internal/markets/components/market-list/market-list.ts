import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { MarketsStore } from '../../markets.store';
import { ActivationPeriods } from '../activation-periods/activation-periods';
import { MarketVersions } from '../market-versions/market-versions';

@Component({
  selector: 'app-market-list',
  host: { class: 'contents' },
  imports: [MarketVersions, ActivationPeriods],
  templateUrl: './market-list.html',
})
export class MarketList {
  readonly store = inject(MarketsStore);
  readonly content = input.required<PageContent<'markets'>>();
}
