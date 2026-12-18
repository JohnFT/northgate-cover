import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { CurrencyInput } from '../../../../../shared/ui/currency-input';
import { NewQuoteStore } from '../../new-quote.store';
import { QuoteChart } from '../quote-chart/quote-chart';
import { QuoteOptions } from '../quote-options/quote-options';

@Component({
  selector: 'app-quote-step-simulation',
  host: { class: 'contents' },
  imports: [QuoteChart, QuoteOptions, CurrencyInput],
  templateUrl: './quote-step-simulation.html',
})
export class QuoteStepSimulation {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
