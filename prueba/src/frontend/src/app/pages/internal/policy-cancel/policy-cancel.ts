import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { ReasonSelect } from '../../../shared/ui/reason-select/reason-select';
import { ICONS } from '../../../shared/util/icons';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyCommand } from '../policy/policy-command';
import { PolicyDetailsStore } from '../policy/policy-details.store';
import { CancelResult } from './components/cancel-result/cancel-result';
import { CancelSimulationPanel } from './components/cancel-simulation-panel/cancel-simulation-panel';

@Component({
  selector: 'app-policy-cancel',
  imports: [
    PolicyLoadStatus,
    PageHeader,
    ReasonSelect,
    CancelResult,
    CancelSimulationPanel,
    RouterLink,
    FormsModule,
    ...FORMAT_PIPES,
  ],
  templateUrl: './policy-cancel.html',
  providers: [PolicyDetailsStore],
})
export class PolicyCancel {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.cancel);
  constructor() {
    this.store.start();
  }
  readonly icons = ICONS;
  readonly cmd = new PolicyCommand('cancel', this.content);
}
