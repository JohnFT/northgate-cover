import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';
import { QuoteIdentification } from '../quote-identification/quote-identification';

@Component({
  selector: 'app-quote-step-business',
  host: { class: 'contents' },
  imports: [QuoteIdentification, PathIcon],
  templateUrl: './quote-step-business.html',
})
export class QuoteStepBusiness {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
