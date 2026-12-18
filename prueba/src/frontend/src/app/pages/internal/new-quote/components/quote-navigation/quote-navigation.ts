import { Component, inject, input, output } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-navigation',
  host: { class: 'contents' },
  imports: [PathIcon],
  templateUrl: './quote-navigation.html',
})
export class QuoteNavigation {
  readonly store = inject(NewQuoteStore);
  readonly content = input.required<PageContent<'record'>>();
  readonly goBack = output<void>();
  readonly restart = output<void>();
  readonly skip = output<void>();
}
