import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { InfoNote } from '../../../shared/ui/info-note/info-note';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { PolicyStrip } from '../../../shared/ui/policy-strip/policy-strip';
import { SummaryCard } from '../../../shared/ui/summary-card/summary-card';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyDetailsStore } from '../policy/policy-details.store';
@Component({
  selector: 'app-policy-movement',
  imports: [
    PolicyLoadStatus,
    PageHeader,
    PolicyStrip,
    SummaryCard,
    InfoNote,
    RouterLink,
    ...FORMAT_PIPES,
  ],
  templateUrl: './policy-movement.html',
  providers: [PolicyDetailsStore],
})
export class PolicyMovement {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.movement);
  constructor() {
    this.store.start(() => this.store.loadEntry());
  }
}
