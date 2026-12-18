import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, FillPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { ValueTiles } from '../../../../../shared/ui/value-tiles/value-tiles';
import { NewQuoteStore } from '../../new-quote.store';

@Component({
  selector: 'app-quote-result',
  host: { class: 'contents' },
  imports: [ValueTiles, PathIcon, RouterLink, MoneyPipe, DayPipe, FillPipe],
  templateUrl: './quote-result.html',
})
export class QuoteResult {
  readonly store = inject(NewQuoteStore);
  readonly items = input.required<string[][]>();
  readonly content = input.required<PageContent<'record'>>();
}
