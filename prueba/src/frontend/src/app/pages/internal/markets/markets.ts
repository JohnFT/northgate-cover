import { PathIcon } from '../../../shared/ui/path-icon/path-icon';
import { ICONS } from '../../../shared/util/icons';
import { Component, inject } from '@angular/core';
import { DayPipe, FillPipe } from '../../../core/content/format.pipes';
import { MarketDialog } from './components/market-dialog/market-dialog';
import { MarketList } from './components/market-list/market-list';
import { MarketsStore } from './markets.store';
export { groupByCurrency } from './markets.store';

@Component({
  selector: 'app-markets',
  providers: [MarketsStore],
  imports: [PathIcon, MarketList, MarketDialog, DayPipe, FillPipe],
  templateUrl: './markets.html',
})
export class Markets {
  readonly icons = ICONS;
  readonly store = inject(MarketsStore);
}
