import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-summary-panel',
  host: { class: 'contents' },
  imports: [PathIcon],
  templateUrl: './quote-summary-panel.html',
})
export class QuoteSummaryPanel {
  readonly store = inject(NewQuoteStore);
  readonly items = input.required<string[][]>();
  readonly content = input.required<PageContent<'record'>>();
}
