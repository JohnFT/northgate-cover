import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, FillPipe } from '../../../../../core/content/format.pipes';
import { CurrencyInput } from '../../../../../shared/ui/currency-input';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';
import { QuoteIdentification } from '../quote-identification/quote-identification';

@Component({
  selector: 'app-quote-step-coverage',
  host: { class: 'contents' },
  imports: [QuoteIdentification, PathIcon, CurrencyInput, DayPipe, FillPipe],
  templateUrl: './quote-step-coverage.html',
})
export class QuoteStepCoverage {
  readonly store = inject(NewQuoteStore);
  readonly items = input.required<string[][]>();
  readonly content = input.required<PageContent<'record'>>();
}
