import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FillPipe } from '../../../../../core/content/format.pipes';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-chart',
  host: { class: 'contents' },
  imports: [FillPipe],
  templateUrl: './quote-chart.html',
})
export class QuoteChart {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
