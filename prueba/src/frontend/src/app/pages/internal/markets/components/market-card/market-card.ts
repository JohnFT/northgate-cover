import { StatusChip } from '../../../../../shared/ui/status-chip/status-chip';
import { ValueTiles } from '../../../../../shared/ui/value-tiles/value-tiles';
import { ActionMenu } from '../../../../../shared/ui/action-menu/action-menu';
import { Tabs } from '../../../../../shared/ui/tabs/tabs';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { ICONS } from '../../../../../shared/util/icons';
import { MarketVersions } from '../market-versions/market-versions';
import { ActivationPeriods } from '../activation-periods/activation-periods';
import { Component, computed, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, fill, FillPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import type { CurrencyMarkets } from '../../markets.store';
import { MarketsStore } from '../../markets.store';

@Component({
  selector: 'app-market-card',
  host: { class: 'card overflow-visible @container block p-3 sm:p-5' },
  imports: [
    MarketVersions,
    ActivationPeriods,
    StatusChip,
    ValueTiles,
    ActionMenu,
    Tabs,
    PathIcon,
    MoneyPipe,
    DayPipe,
    FillPipe,
  ],
  templateUrl: './market-card.html',
})
export class MarketCard {
  readonly name = computed(() => {
    const locale = this.content().format.locale;
    const code = this.currency().currency;
    const name = new Intl.DisplayNames(locale, { type: 'currency' }).of(code) ?? code;
    return name.charAt(0).toLocaleUpperCase(locale) + name.slice(1);
  });
  readonly actions = computed(() => {
    const m = this.currency(),
      t = this.content().texts;
    const v = m.activeVersion ?? m.versions[0];
    const params = { market: v.marketId, version: v.version };
    const actions = [
      { label: fill(t.newVersion, params), run: () => this.store.openVersion(v) },
      { label: fill(t.schedule, params), run: () => this.store.openEnable(v) },
    ];
    const active = m.active;
    if (active) actions.push({ label: t.periods.endCurrent, run: () => this.store.openEnd(active) });
    return actions;
  });
  readonly thresholds = ['riskLoadingThreshold', 'manualReviewThreshold'] as const;
  readonly icons = ICONS;
  readonly store = inject(MarketsStore);
  readonly currency = input.required<CurrencyMarkets>();
  readonly content = input.required<PageContent<'markets'>>();
}
