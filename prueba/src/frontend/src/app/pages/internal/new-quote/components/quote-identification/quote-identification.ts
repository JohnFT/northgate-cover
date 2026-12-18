import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-identification',
  host: { class: 'contents' },
  imports: [],
  templateUrl: './quote-identification.html',
})
export class QuoteIdentification {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
