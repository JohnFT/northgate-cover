import { Component, inject } from '@angular/core';
import { DayPipe, FillPipe, MoneyPipe } from '../../../core/content/format.pipes';
import { QuoteNavigation } from './components/quote-navigation/quote-navigation';
import { QuoteProgress } from './components/quote-progress/quote-progress';
import { QuoteResult } from './components/quote-result/quote-result';
import { QuoteStepBusiness } from './components/quote-step-business/quote-step-business';
import { QuoteStepCoverage } from './components/quote-step-coverage/quote-step-coverage';
import { QuoteStepReview } from './components/quote-step-review/quote-step-review';
import { QuoteStepSimulation } from './components/quote-step-simulation/quote-step-simulation';
import { QuoteSummaryPanel } from './components/quote-summary-panel/quote-summary-panel';
import { NewQuoteStore } from './new-quote.store';

@Component({
  selector: 'app-new-quote',
  providers: [NewQuoteStore],
  imports: [
    QuoteResult,
    QuoteStepBusiness,
    QuoteStepCoverage,
    QuoteStepReview,
    QuoteSummaryPanel,
    QuoteNavigation,
    QuoteProgress,
    QuoteStepSimulation,
    MoneyPipe,
    DayPipe,
    FillPipe,
  ],
  templateUrl: './new-quote.html',
})
export class NewQuote {
  readonly store = inject(NewQuoteStore);
  canLeave() {
    return this.store.canLeave();
  }
}
