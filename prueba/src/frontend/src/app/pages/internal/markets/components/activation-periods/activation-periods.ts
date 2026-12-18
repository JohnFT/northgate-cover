import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, FillPipe } from '../../../../../core/content/format.pipes';
import type { CurrencyMarkets } from '../../markets.store';
import { MarketsStore } from '../../markets.store';

@Component({
  selector: 'app-activation-periods',
  host: { class: 'contents' },
  imports: [DayPipe, FillPipe],
  templateUrl: './activation-periods.html',
})
export class ActivationPeriods {
  readonly store = inject(MarketsStore);
  readonly currency = input.required<CurrencyMarkets>();
  readonly content = input.required<PageContent<'markets'>>();
}
