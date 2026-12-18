import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-progress',
  host: { class: 'contents' },
  imports: [PathIcon],
  templateUrl: './quote-progress.html',
})
export class QuoteProgress {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
}
