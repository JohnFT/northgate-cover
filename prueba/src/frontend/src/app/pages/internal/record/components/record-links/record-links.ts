import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import type { QuoteView } from '@shared/contracts/quote.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { RecordPageStore } from '../../record.store';

@Component({
  selector: 'app-record-links',
  host: { class: 'contents' },
  imports: [PathIcon, RouterLink],
  templateUrl: './record-links.html',
})
export class RecordLinks {
  readonly store = inject(RecordPageStore);
  readonly item = input.required<QuoteView>();
  readonly content = input.required<PageContent<'record'>>();
}
