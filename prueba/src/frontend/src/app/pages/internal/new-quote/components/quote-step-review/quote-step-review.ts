import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-step-review',
  host: { class: 'contents' },
  imports: [PathIcon],
  templateUrl: './quote-step-review.html',
})
export class QuoteStepReview {
  readonly store = inject(NewQuoteStore);
  readonly items = input.required<string[][]>();
  readonly content = input.required<PageContent<'record'>>();
}
