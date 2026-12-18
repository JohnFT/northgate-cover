import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { ResultBanner } from '../../../shared/ui/result-banner/result-banner';
import { StatusChip } from '../../../shared/ui/status-chip/status-chip';
import { SummaryCard } from '../../../shared/ui/summary-card/summary-card';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyDetailsStore } from '../policy/policy-details.store';
@Component({
  selector: 'app-policy-endorsement',
  imports: [
    PolicyLoadStatus,
    PageHeader,
    SummaryCard,
    ResultBanner,
    StatusChip,
    RouterLink,
    ...FORMAT_PIPES,
  ],
  templateUrl: './policy-endorsement.html',
  providers: [PolicyDetailsStore],
})
export class PolicyEndorsement {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.endorsement);
  constructor() {
    this.store.start(() => this.store.loadEntry());
  }
}
