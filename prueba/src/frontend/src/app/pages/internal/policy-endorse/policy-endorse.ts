import { InfoNote } from '../../../shared/ui/info-note/info-note';
import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { FORMAT_PIPES } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { CurrencyInput } from '../../../shared/ui/currency-input';
import { PageHeader } from '../../../shared/ui/page-header/page-header';
import { PolicyStrip } from '../../../shared/ui/policy-strip/policy-strip';
import { ReasonSelect } from '../../../shared/ui/reason-select/reason-select';
import { PolicyLoadStatus } from '../policy/components/policy-load-status/policy-load-status';
import { PolicyCommand } from '../policy/policy-command';
import { PolicyDetailsStore } from '../policy/policy-details.store';
import { EndorseResult } from './components/endorse-result/endorse-result';
import { EndorseSimulationPanel } from './components/endorse-simulation-panel/endorse-simulation-panel';
@Component({
  selector: 'app-policy-endorse',
  imports: [
    InfoNote,
    PolicyLoadStatus,
    PageHeader,
    PolicyStrip,
    ReasonSelect,
    EndorseResult,
    EndorseSimulationPanel,
    RouterLink,
    FormsModule,
    CurrencyInput,
    ...FORMAT_PIPES,
  ],
  templateUrl: './policy-endorse.html',
  providers: [PolicyDetailsStore],
})
export class PolicyEndorse {
  readonly store = inject(PolicyDetailsStore);
  readonly content = injectPageContent('record', (t) => t.screen.endorse);
  constructor() {
    this.store.start();
  }
  readonly cmd = new PolicyCommand('endorse', this.content);
}
