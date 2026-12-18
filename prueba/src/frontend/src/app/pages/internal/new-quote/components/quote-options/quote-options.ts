import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { MoneyPipe } from '../../../../../core/content/format.pipes';
import { CurrencyInput } from '../../../../../shared/ui/currency-input';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-options',
  host: { class: 'contents' },
  imports: [CurrencyInput, MoneyPipe],
  templateUrl: './quote-options.html',
})
export class QuoteOptions {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
