import { DetailRows } from '../../../shared/ui/detail-rows/detail-rows';
import { PathIcon } from '../../../shared/ui/path-icon/path-icon';
import { ValueTiles } from '../../../shared/ui/value-tiles/value-tiles';

import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { PolicyStrip } from '../../../shared/ui/policy-strip/policy-strip';
import { ICONS } from '../../../shared/util/icons';
import { PolicyHistoryTabs } from './components/policy-history-tabs/policy-history-tabs';
import { PolicyInfoCard } from './components/policy-info-card/policy-info-card';
import { PolicyLoadStatus } from './components/policy-load-status/policy-load-status';
import { PolicyOverviewCard } from './components/policy-overview-card/policy-overview-card';
import { PolicyVersionsCard } from './components/policy-versions-card/policy-versions-card';
import { ScheduledCancellationCard } from './components/scheduled-cancellation-card/scheduled-cancellation-card';
import { PolicyDetailsStore } from './policy-details.store';

@Component({
  selector: 'app-policy',
  imports: [
    PathIcon,
    ValueTiles,
    DetailRows,
    PolicyLoadStatus,
    PageHeader,
    PolicyStrip,
    ScheduledCancellationCard,
    PolicyOverviewCard,
    PolicyInfoCard,
    PolicyHistoryTabs,
    PolicyVersionsCard,
    RouterLink,

    ...FORMAT_PIPES,
  ],
  templateUrl: './policy.html',
  providers: [PolicyDetailsStore],
})
export class Policy {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.titles.policy);
  constructor() {
    this.store.start((value) => this.store.loadRefund(value));
  }
  readonly icons = ICONS;
}
