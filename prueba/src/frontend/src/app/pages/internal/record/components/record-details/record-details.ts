import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DetailRows } from '../../../../../shared/ui/detail-rows/detail-rows';
import { ValueTiles } from '../../../../../shared/ui/value-tiles/value-tiles';

import type { QuoteView } from '@shared/contracts/quote.contract';
import { DayPipe, FillPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import { RecordPageStore } from '../../record.store';

@Component({
  selector: 'app-record-details',
  host: { class: 'contents' },
  imports: [ValueTiles, DetailRows, MoneyPipe, DayPipe, FillPipe],
  templateUrl: './record-details.html',
})
export class RecordDetails {
  readonly store = inject(RecordPageStore);
  readonly item = input.required<QuoteView>();
  readonly content = input.required<PageContent<'record'>>();
}
