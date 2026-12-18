import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { QuoteView } from '@shared/contracts/quote.contract';
import { StatusChip } from '../../../../../shared/ui/status-chip/status-chip';
import { RecordPageStore } from '../../record.store';

@Component({
  selector: 'app-record-header',
  host: { class: 'contents' },
  imports: [StatusChip],
  templateUrl: './record-header.html',
})
export class RecordHeader {
  readonly store = inject(RecordPageStore);
  readonly item = input.required<QuoteView>();
  readonly content = input.required<PageContent<'record'>>();
}
