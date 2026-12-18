import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { QuoteView } from '@shared/contracts/quote.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { RecordPageStore } from '../../record.store';

@Component({
  selector: 'app-record-status',
  host: { class: 'contents' },
  imports: [PathIcon],
  templateUrl: './record-status.html',
})
export class RecordStatus {
  readonly store = inject(RecordPageStore);
  readonly item = input.required<QuoteView>();
  readonly content = input.required<PageContent<'record'>>();
}
